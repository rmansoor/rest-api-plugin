package com.crosswalkdata.di.trans.steps.restapi;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Walks the pages of an API response, one page per {@link #next()} call. */
public class Paginator {

  public enum Mode { NONE, PAGE_NUMBER, OFFSET, CURSOR, NEXT_URL, LINK_HEADER }

  /** Request and pagination settings, already variable-substituted. */
  public static final class Settings {
    public String url;
    public String method = "GET";
    public String body;
    public Map<String, String> queryParams = new LinkedHashMap<>();
    public String recordsPath;
    public Mode mode = Mode.NONE;
    /** page number: page parameter; offset: offset parameter; cursor: cursor parameter. */
    public String pageParam;
    public long firstPage = 1;
    /** page size parameter (page number and offset modes), e.g. per_page or limit; blank sends none. */
    public String sizeParam;
    public int pageSize;
    /** cursor: path of the next cursor; next URL: path of the next page's URL. */
    public String nextPath;
    public int maxPages;
    public long delayMillis;
  }

  /** One page of records. */
  public static final class Page {
    public final int number;
    public final List<JsonNode> records;

    Page( int number, List<JsonNode> records ) {
      this.number = number;
      this.records = records;
    }
  }

  private static final Pattern NEXT_LINK = Pattern.compile( "<([^>]+)>\\s*;[^,]*rel=\"?next\"?", Pattern.CASE_INSENSITIVE );

  private final ApiClient client;
  private final Settings s;
  private final java.util.function.LongConsumer sleeper;
  private String nextUrl;
  private long position;
  private String cursor;
  private int pages;
  private boolean done;

  public Paginator( ApiClient client, Settings settings ) {
    this( client, settings, millis -> {
      try {
        Thread.sleep( millis );
      } catch ( InterruptedException e ) {
        Thread.currentThread().interrupt();
      }
    } );
  }

  Paginator( ApiClient client, Settings settings, java.util.function.LongConsumer sleeper ) {
    this.client = client;
    this.s = settings;
    this.sleeper = sleeper;
    this.position = s.firstPage; // first page number, or first offset in OFFSET mode
  }

  /** The next page, or null when the API has no more. */
  public Page next() throws IOException {
    if ( done || ( s.maxPages > 0 && pages >= s.maxPages ) ) {
      return null;
    }
    if ( pages > 0 && s.delayMillis > 0 ) {
      sleeper.accept( s.delayMillis );
    }
    String url = pages > 0 && nextUrl != null ? nextUrl : withQuery( s.url, query() );
    ApiClient.Response response = client.send( s.method, url, s.body );
    List<JsonNode> records = JsonPaths.records( response.body, s.recordsPath );
    pages++;
    switch ( s.mode ) {
      case PAGE_NUMBER:
        position++;
        done = records.isEmpty() || ( s.pageSize > 0 && records.size() < s.pageSize );
        break;
      case OFFSET:
        position += records.size();
        done = records.isEmpty() || ( s.pageSize > 0 && records.size() < s.pageSize );
        break;
      case CURSOR:
        cursor = JsonPaths.text( JsonPaths.get( response.body, s.nextPath ) );
        done = cursor == null || records.isEmpty();
        break;
      case NEXT_URL:
        nextUrl = resolve( url, JsonPaths.text( JsonPaths.get( response.body, s.nextPath ) ) );
        done = nextUrl == null || records.isEmpty();
        break;
      case LINK_HEADER:
        nextUrl = resolve( url, nextLink( response.link ) );
        done = nextUrl == null || records.isEmpty();
        break;
      default:
        done = true;
    }
    return new Page( pages, records );
  }

  private Map<String, String> query() {
    Map<String, String> q = new LinkedHashMap<>( s.queryParams );
    switch ( s.mode ) {
      case PAGE_NUMBER:
      case OFFSET:
        q.put( s.pageParam, String.valueOf( position ) );
        if ( s.sizeParam != null && !s.sizeParam.isEmpty() && s.pageSize > 0 ) {
          q.put( s.sizeParam, String.valueOf( s.pageSize ) );
        }
        break;
      case CURSOR:
        if ( cursor != null ) {
          q.put( s.pageParam, cursor );
        }
        if ( s.sizeParam != null && !s.sizeParam.isEmpty() && s.pageSize > 0 ) {
          q.put( s.sizeParam, String.valueOf( s.pageSize ) );
        }
        break;
      default:
        break;
    }
    return q;
  }

  static String withQuery( String url, Map<String, String> params ) {
    if ( params.isEmpty() ) {
      return url;
    }
    List<String> parts = new ArrayList<>();
    params.forEach( ( k, v ) -> parts.add( URLEncoder.encode( k, StandardCharsets.UTF_8 ) + "="
      + URLEncoder.encode( v == null ? "" : v, StandardCharsets.UTF_8 ) ) );
    return url + ( url.contains( "?" ) ? "&" : "?" ) + String.join( "&", parts );
  }

  static String nextLink( String linkHeader ) {
    if ( linkHeader == null ) {
      return null;
    }
    Matcher m = NEXT_LINK.matcher( linkHeader );
    return m.find() ? m.group( 1 ).trim() : null;
  }

  /** Resolves a relative next-page link against the URL just fetched. */
  static String resolve( String base, String next ) {
    if ( next == null || next.trim().isEmpty() ) {
      return null;
    }
    return URI.create( base ).resolve( next.trim() ).toString();
  }
}
