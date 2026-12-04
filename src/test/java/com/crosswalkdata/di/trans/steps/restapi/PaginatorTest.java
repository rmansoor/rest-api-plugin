package com.crosswalkdata.di.trans.steps.restapi;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class PaginatorTest {

  private MockApi api;
  private final List<Long> sleeps = new ArrayList<>();

  @Before
  public void start() throws IOException {
    api = new MockApi();
  }

  @After
  public void stop() {
    api.close();
  }

  private ApiClient client( ApiClient.Settings settings ) {
    settings.retryBaseDelayMillis = 1;
    return new ApiClient( settings, sleeps::add );
  }

  private List<Integer> ids( ApiClient client, Paginator.Settings s, List<Integer> pageSizes ) throws IOException {
    Paginator p = new Paginator( client, s, sleeps::add );
    List<Integer> ids = new ArrayList<>();
    Paginator.Page page;
    while ( ( page = p.next() ) != null ) {
      pageSizes.add( page.records.size() );
      for ( JsonNode r : page.records ) {
        ids.add( r.path( "id" ).asInt() );
      }
    }
    return ids;
  }

  private static final List<Integer> ALL = List.of( 1, 2, 3, 4, 5, 6, 7 );

  @Test
  public void pageNumberPaginationWithOAuth2() throws Exception {
    ApiClient.Settings auth = new ApiClient.Settings();
    auth.auth = ApiClient.Auth.OAUTH2_CLIENT_CREDENTIALS;
    auth.tokenUrl = api.base() + "/oauth/token";
    auth.clientId = "pdi";
    auth.clientSecret = "s3cret";
    Paginator.Settings s = new Paginator.Settings();
    s.url = api.base() + "/page";
    s.recordsPath = "data";
    s.mode = Paginator.Mode.PAGE_NUMBER;
    s.pageParam = "page";
    s.firstPage = 1;
    s.sizeParam = "per_page";
    s.pageSize = 3;
    List<Integer> sizes = new ArrayList<>();
    assertEquals( ALL, ids( client( auth ), s, sizes ) );
    assertEquals( "stops on the short last page", List.of( 3, 3, 1 ), sizes );
    assertEquals( "the token is fetched once and reused", 1, api.tokenRequests.get() );
  }

  @Test
  public void expiredTokenIsRefreshedOnceOn401() throws Exception {
    ApiClient.Settings auth = new ApiClient.Settings();
    auth.auth = ApiClient.Auth.OAUTH2_CLIENT_CREDENTIALS;
    auth.tokenUrl = api.base() + "/oauth/token";
    auth.clientId = "pdi";
    auth.clientSecret = "s3cret";
    ApiClient client = client( auth );
    client.send( "GET", api.base() + "/page?page=1&per_page=1", null );
    api.validToken = "rotated-by-server"; // the server revokes the cached token
    ApiClient.Response r = client.send( "GET", api.base() + "/page?page=1&per_page=1", null );
    assertEquals( 200, r.status );
    assertEquals( 2, api.tokenRequests.get() );
  }

  @Test
  public void badClientCredentialsAreReportedWithoutTheSecret() {
    ApiClient.Settings auth = new ApiClient.Settings();
    auth.auth = ApiClient.Auth.OAUTH2_CLIENT_CREDENTIALS;
    auth.tokenUrl = api.base() + "/oauth/token";
    auth.clientId = "pdi";
    auth.clientSecret = "wrong-secret";
    try {
      client( auth ).send( "GET", api.base() + "/page?page=1&per_page=1", null );
      fail( "bad credentials must fail" );
    } catch ( IOException e ) {
      assertTrue( e.getMessage(), e.getMessage().contains( "HTTP 401" ) );
      assertTrue( "the secret must not be in the message", !e.getMessage().contains( "wrong-secret" ) );
    }
  }

  @Test
  public void offsetPagination() throws Exception {
    Paginator.Settings s = new Paginator.Settings();
    s.url = api.base() + "/offset";
    s.recordsPath = "$.products";
    s.mode = Paginator.Mode.OFFSET;
    s.pageParam = "skip";
    s.firstPage = 0;
    s.sizeParam = "limit";
    s.pageSize = 4;
    assertEquals( ALL, ids( client( new ApiClient.Settings() ), s, new ArrayList<>() ) );
  }

  @Test
  public void cursorPagination() throws Exception {
    Paginator.Settings s = new Paginator.Settings();
    s.url = api.base() + "/cursor";
    s.recordsPath = "results";
    s.mode = Paginator.Mode.CURSOR;
    s.pageParam = "cursor";
    s.nextPath = "meta.next_cursor";
    assertEquals( ALL, ids( client( new ApiClient.Settings() ), s, new ArrayList<>() ) );
  }

  @Test
  public void nextUrlInTheBodyRelativeLinksResolved() throws Exception {
    Paginator.Settings s = new Paginator.Settings();
    s.url = api.base() + "/next";
    s.recordsPath = "items";
    s.mode = Paginator.Mode.NEXT_URL;
    s.nextPath = "links.next";
    assertEquals( ALL, ids( client( new ApiClient.Settings() ), s, new ArrayList<>() ) );
  }

  @Test
  public void linkHeaderPaginationOnARootArray() throws Exception {
    Paginator.Settings s = new Paginator.Settings();
    s.url = api.base() + "/link";
    s.mode = Paginator.Mode.LINK_HEADER;
    assertEquals( ALL, ids( client( new ApiClient.Settings() ), s, new ArrayList<>() ) );
  }

  @Test
  public void maxPagesStopsEarly() throws Exception {
    Paginator.Settings s = new Paginator.Settings();
    s.url = api.base() + "/cursor";
    s.recordsPath = "results";
    s.mode = Paginator.Mode.CURSOR;
    s.pageParam = "cursor";
    s.nextPath = "meta.next_cursor";
    s.maxPages = 2;
    assertEquals( List.of( 1, 2, 3, 4, 5, 6 ), ids( client( new ApiClient.Settings() ), s, new ArrayList<>() ) );
  }

  @Test
  public void rateLimitsAndServerErrorsAreRetried() throws Exception {
    ApiClient.Response r = client( new ApiClient.Settings() ).send( "GET", api.base() + "/flaky", null );
    assertEquals( 200, r.status );
    assertEquals( 3, api.flakyCalls.get() );
    assertEquals( "Retry-After: 0 honoured, then exponential backoff", List.of( 0L, 2L ), sleeps );
  }

  @Test
  public void clientErrorsFailWithTheServerMessage() {
    try {
      client( new ApiClient.Settings() ).send( "GET", api.base() + "/broken?api_key=abc", null );
      fail( "404 must fail" );
    } catch ( IOException e ) {
      assertTrue( e.getMessage(), e.getMessage().contains( "HTTP 404" ) && e.getMessage().contains( "no such resource" ) );
      assertTrue( "query strings (which may hold keys) are not logged", !e.getMessage().contains( "abc" ) );
    }
  }

  @Test
  public void jsonPaths() throws Exception {
    JsonNode n = ApiClient.JSON.readTree( "{\"a\":{\"b\":[{\"c\":1.10},{\"c\":2}]},\"e\":\"\"}" );
    assertEquals( "1.10", JsonPaths.text( JsonPaths.get( n, "a.b[0].c" ) ) );
    assertEquals( "2", JsonPaths.text( JsonPaths.get( n, "$.a.b[1].c" ) ) );
    assertEquals( null, JsonPaths.text( JsonPaths.get( n, "a.x.y" ) ) );
    assertEquals( null, JsonPaths.text( JsonPaths.get( n, "e" ) ) );
    assertEquals( 2, JsonPaths.records( n, "a.b" ).size() );
  }
}
