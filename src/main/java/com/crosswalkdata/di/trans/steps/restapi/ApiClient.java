package com.crosswalkdata.di.trans.steps.restapi;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.LongConsumer;

/**
 * HTTP calls with authentication, retries and an OAuth2 client-credentials token cache. Independent of PDI so it can
 * be tested against a local server.
 */
public class ApiClient {

  public enum Auth { NONE, BASIC, BEARER, API_KEY, OAUTH2_CLIENT_CREDENTIALS }

  /** Connection and authentication settings, already variable-substituted and decrypted. */
  public static final class Settings {
    public Auth auth = Auth.NONE;
    public String username;
    public String password;
    public String token;
    public String apiKeyHeader = "X-API-Key";
    public String apiKey;
    public String tokenUrl;
    public String clientId;
    public String clientSecret;
    public String scope;
    public Map<String, String> headers = new LinkedHashMap<>();
    public int connectTimeoutSeconds = 30;
    public int readTimeoutSeconds = 60;
    public int maxRetries = 3;
    public long retryBaseDelayMillis = 1000;
  }

  /** A response: status, body as JSON, and the Link header (for Link-header pagination). */
  public static final class Response {
    public final int status;
    public final JsonNode body;
    public final String link;

    Response( int status, JsonNode body, String link ) {
      this.status = status;
      this.body = body;
      this.link = link;
    }
  }

  /** Decimals stay exact, including their scale: 1.10 is read as 1.10, not 1.1 or a double. */
  public static final ObjectMapper JSON = new ObjectMapper()
    .enable( DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS )
    .setNodeFactory( com.fasterxml.jackson.databind.node.JsonNodeFactory.withExactBigDecimals( true ) );

  private final Settings settings;
  private final HttpClient http;
  private final LongConsumer sleeper;
  private String accessToken;
  private long accessTokenExpiresAt;

  public ApiClient( Settings settings ) {
    this( settings, millis -> {
      try {
        Thread.sleep( millis );
      } catch ( InterruptedException e ) {
        Thread.currentThread().interrupt();
      }
    } );
  }

  ApiClient( Settings settings, LongConsumer sleeper ) {
    this.settings = settings;
    this.sleeper = sleeper;
    this.http = HttpClient.newBuilder()
      .connectTimeout( Duration.ofSeconds( settings.connectTimeoutSeconds ) )
      .followRedirects( HttpClient.Redirect.NORMAL )
      .build();
  }

  /** Sends a request, retrying 429/5xx/network errors, and refreshing an OAuth2 token once on 401. */
  public Response send( String method, String url, String body ) throws IOException {
    boolean refreshedToken = false;
    for ( int attempt = 0; ; attempt++ ) {
      HttpResponse<String> response;
      try {
        response = http.send( request( method, url, body ), HttpResponse.BodyHandlers.ofString( StandardCharsets.UTF_8 ) );
      } catch ( IOException e ) {
        if ( attempt >= settings.maxRetries ) {
          throw new IOException( "Request to " + safe( url ) + " failed after " + ( attempt + 1 ) + " attempt(s): "
            + e.getMessage(), e );
        }
        sleeper.accept( backoff( attempt, null ) );
        continue;
      } catch ( InterruptedException e ) {
        Thread.currentThread().interrupt();
        throw new IOException( "Interrupted while calling " + safe( url ), e );
      }
      int status = response.statusCode();
      if ( status == 401 && settings.auth == Auth.OAUTH2_CLIENT_CREDENTIALS && !refreshedToken ) {
        accessToken = null; // token revoked or expired early: fetch a new one once
        refreshedToken = true;
        attempt--;
        continue;
      }
      if ( ( status == 429 || status >= 500 ) && attempt < settings.maxRetries ) {
        sleeper.accept( backoff( attempt, response.headers().firstValue( "Retry-After" ).orElse( null ) ) );
        continue;
      }
      if ( status < 200 || status >= 300 ) {
        throw new IOException( "HTTP " + status + " from " + safe( url ) + ": " + abbreviate( response.body() ) );
      }
      String text = response.body();
      JsonNode json = text == null || text.trim().isEmpty()
        ? com.fasterxml.jackson.databind.node.NullNode.getInstance() : JSON.readTree( text );
      return new Response( status, json, response.headers().firstValue( "Link" ).orElse( null ) );
    }
  }

  private HttpRequest request( String method, String url, String body ) throws IOException {
    HttpRequest.Builder b = HttpRequest.newBuilder( URI.create( url ) )
      .timeout( Duration.ofSeconds( settings.readTimeoutSeconds ) )
      .header( "Accept", "application/json" );
    settings.headers.forEach( b::header );
    switch ( settings.auth ) {
      case BASIC:
        b.header( "Authorization", "Basic " + Base64.getEncoder().encodeToString(
          ( nz( settings.username ) + ":" + nz( settings.password ) ).getBytes( StandardCharsets.UTF_8 ) ) );
        break;
      case BEARER:
        b.header( "Authorization", "Bearer " + nz( settings.token ) );
        break;
      case API_KEY:
        b.header( nz( settings.apiKeyHeader ), nz( settings.apiKey ) );
        break;
      case OAUTH2_CLIENT_CREDENTIALS:
        b.header( "Authorization", "Bearer " + accessToken() );
        break;
      default:
        break;
    }
    if ( "POST".equalsIgnoreCase( method ) ) {
      if ( settings.headers.keySet().stream().noneMatch( "Content-Type"::equalsIgnoreCase ) ) {
        b.header( "Content-Type", "application/json" );
      }
      b.POST( HttpRequest.BodyPublishers.ofString( nz( body ), StandardCharsets.UTF_8 ) );
    } else {
      b.GET();
    }
    return b.build();
  }

  /** The cached client-credentials token, fetched or refreshed when missing or (nearly) expired. */
  private String accessToken() throws IOException {
    if ( accessToken != null && System.currentTimeMillis() < accessTokenExpiresAt ) {
      return accessToken;
    }
    StringBuilder form = new StringBuilder( "grant_type=client_credentials" );
    form.append( "&client_id=" ).append( enc( settings.clientId ) );
    form.append( "&client_secret=" ).append( enc( settings.clientSecret ) );
    if ( settings.scope != null && !settings.scope.trim().isEmpty() ) {
      form.append( "&scope=" ).append( enc( settings.scope.trim() ) );
    }
    HttpRequest request = HttpRequest.newBuilder( URI.create( settings.tokenUrl ) )
      .timeout( Duration.ofSeconds( settings.readTimeoutSeconds ) )
      .header( "Content-Type", "application/x-www-form-urlencoded" )
      .header( "Accept", "application/json" )
      .POST( HttpRequest.BodyPublishers.ofString( form.toString() ) )
      .build();
    HttpResponse<String> response;
    try {
      response = http.send( request, HttpResponse.BodyHandlers.ofString( StandardCharsets.UTF_8 ) );
    } catch ( InterruptedException e ) {
      Thread.currentThread().interrupt();
      throw new IOException( "Interrupted while requesting an OAuth2 token", e );
    }
    if ( response.statusCode() != 200 ) {
      // never include the client secret; the server's error text is safe to show
      throw new IOException( "The OAuth2 token request to " + safe( settings.tokenUrl ) + " failed with HTTP "
        + response.statusCode() + ": " + abbreviate( response.body() ) );
    }
    JsonNode json = JSON.readTree( response.body() );
    String token = JsonPaths.text( json.path( "access_token" ) );
    if ( token == null ) {
      throw new IOException( "The OAuth2 token response from " + safe( settings.tokenUrl ) + " has no access_token" );
    }
    long expiresIn = json.path( "expires_in" ).asLong( 3600 );
    accessToken = token;
    // refresh 30 seconds early (or halfway for very short-lived tokens)
    accessTokenExpiresAt = System.currentTimeMillis() + Math.max( expiresIn * 500, ( expiresIn - 30 ) * 1000 );
    return accessToken;
  }

  long backoff( int attempt, String retryAfter ) {
    if ( retryAfter != null ) {
      try {
        return Math.min( 120_000, Long.parseLong( retryAfter.trim() ) * 1000 );
      } catch ( NumberFormatException ignored ) {
        // an HTTP date: fall back to exponential backoff
      }
    }
    return Math.min( 30_000, settings.retryBaseDelayMillis * ( 1L << Math.min( attempt, 5 ) ) );
  }

  private static String enc( String value ) {
    return URLEncoder.encode( nz( value ), StandardCharsets.UTF_8 );
  }

  private static String nz( String value ) {
    return value == null ? "" : value;
  }

  /** The URL without its query string, so API keys passed as parameters never reach logs. */
  static String safe( String url ) {
    int q = url == null ? -1 : url.indexOf( '?' );
    return q < 0 ? url : url.substring( 0, q ) + "?…";
  }

  private static String abbreviate( String text ) {
    if ( text == null ) {
      return "";
    }
    String t = text.replaceAll( "\\s+", " " ).trim();
    return t.length() > 300 ? t.substring( 0, 300 ) + "…" : t;
  }
}
