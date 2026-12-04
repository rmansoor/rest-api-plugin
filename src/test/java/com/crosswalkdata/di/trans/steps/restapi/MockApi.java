package com.crosswalkdata.di.trans.steps.restapi;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A local API with every pagination style, OAuth2 client credentials and transient failures, for tests and the
 * end-to-end check. 7 items: {"id": n, "name": "item n", "price": n.25}.
 */
public final class MockApi implements AutoCloseable {
  static final int ITEMS = 7;
  final HttpServer server;
  final AtomicInteger tokenRequests = new AtomicInteger();
  final AtomicInteger flakyCalls = new AtomicInteger();
  volatile String validToken = "token-1";

  public MockApi() throws IOException {
    this( 0 );
  }

  public MockApi( int port ) throws IOException {
    server = HttpServer.create( new InetSocketAddress( "127.0.0.1", port ), 0 );
    server.createContext( "/oauth/token", this::token );
    server.createContext( "/page", ex -> {
      if ( !authorized( ex ) ) {
        return;
      }
      Map<String, String> q = query( ex );
      int page = Integer.parseInt( q.get( "page" ) );
      int size = Integer.parseInt( q.get( "per_page" ) );
      send( ex, 200, "{\"data\":" + items( ( page - 1 ) * size, size ) + "}", null );
    } );
    server.createContext( "/offset", ex -> {
      Map<String, String> q = query( ex );
      int offset = Integer.parseInt( q.get( "skip" ) );
      int limit = Integer.parseInt( q.get( "limit" ) );
      send( ex, 200, "{\"products\":" + items( offset, limit ) + ",\"total\":" + ITEMS + "}", null );
    } );
    server.createContext( "/cursor", ex -> {
      String c = query( ex ).get( "cursor" );
      int start = c == null ? 0 : Integer.parseInt( c.substring( 1 ) );
      String next = start + 3 < ITEMS ? "\"c" + ( start + 3 ) + "\"" : "null";
      send( ex, 200, "{\"results\":" + items( start, 3 ) + ",\"meta\":{\"next_cursor\":" + next + "}}", null );
    } );
    server.createContext( "/next", ex -> {
      String s = query( ex ).get( "start" );
      int start = s == null ? 0 : Integer.parseInt( s );
      String next = start + 3 < ITEMS ? "\"/next?start=" + ( start + 3 ) + "\"" : "null";
      send( ex, 200, "{\"items\":" + items( start, 3 ) + ",\"links\":{\"next\":" + next + "}}", null );
    } );
    server.createContext( "/link", ex -> {
      String s = query( ex ).get( "start" );
      int start = s == null ? 0 : Integer.parseInt( s );
      String link = start + 3 < ITEMS ? "<http://127.0.0.1:" + server.getAddress().getPort() + "/link?start="
        + ( start + 3 ) + ">; rel=\"next\", <http://x/first>; rel=\"first\"" : null;
      send( ex, 200, items( start, 3 ), link );
    } );
    server.createContext( "/flaky", ex -> {
      int call = flakyCalls.incrementAndGet();
      if ( call == 1 ) {
        ex.getResponseHeaders().add( "Retry-After", "0" );
        send( ex, 429, "{\"error\":\"slow down\"}", null );
      } else if ( call == 2 ) {
        send( ex, 503, "unavailable", null );
      } else {
        send( ex, 200, items( 0, 2 ), null );
      }
    } );
    server.createContext( "/broken", ex -> send( ex, 404, "{\"error\":\"no such resource\"}", null ) );
    server.start();
  }

  public String base() {
    return "http://127.0.0.1:" + server.getAddress().getPort();
  }

  private void token( HttpExchange ex ) throws IOException {
    String form = new String( ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8 );
    Map<String, String> f = parse( form );
    if ( !"client_credentials".equals( f.get( "grant_type" ) ) || !"pdi".equals( f.get( "client_id" ) )
      || !"s3cret".equals( f.get( "client_secret" ) ) ) {
      send( ex, 401, "{\"error\":\"invalid_client\"}", null );
      return;
    }
    validToken = "token-" + tokenRequests.incrementAndGet();
    send( ex, 200, "{\"access_token\":\"" + validToken + "\",\"token_type\":\"Bearer\",\"expires_in\":3600}", null );
  }

  private boolean authorized( HttpExchange ex ) throws IOException {
    String auth = ex.getRequestHeaders().getFirst( "Authorization" );
    if ( auth == null || !auth.equals( "Bearer " + validToken ) ) {
      send( ex, 401, "{\"error\":\"invalid_token\"}", null );
      return false;
    }
    return true;
  }

  static String items( int start, int count ) {
    StringBuilder sb = new StringBuilder( "[" );
    for ( int i = start; i < Math.min( ITEMS, start + count ); i++ ) {
      if ( sb.length() > 1 ) {
        sb.append( ',' );
      }
      int id = i + 1;
      sb.append( "{\"id\":" ).append( id ).append( ",\"name\":\"item " ).append( id )
        .append( "\",\"price\":" ).append( id ).append( ".25,\"tags\":[\"t" ).append( id ).append( "\"]}" );
    }
    return sb.append( ']' ).toString();
  }

  private static Map<String, String> query( HttpExchange ex ) {
    return parse( ex.getRequestURI().getRawQuery() );
  }

  private static Map<String, String> parse( String raw ) {
    Map<String, String> m = new HashMap<>();
    if ( raw == null || raw.isEmpty() ) {
      return m;
    }
    for ( String kv : raw.split( "&" ) ) {
      int eq = kv.indexOf( '=' );
      m.put( URLDecoder.decode( eq < 0 ? kv : kv.substring( 0, eq ), StandardCharsets.UTF_8 ),
        eq < 0 ? "" : URLDecoder.decode( kv.substring( eq + 1 ), StandardCharsets.UTF_8 ) );
    }
    return m;
  }

  private static void send( HttpExchange ex, int status, String body, String link ) throws IOException {
    byte[] bytes = body.getBytes( StandardCharsets.UTF_8 );
    ex.getResponseHeaders().add( "Content-Type", "application/json" );
    if ( link != null ) {
      ex.getResponseHeaders().add( "Link", link );
    }
    ex.sendResponseHeaders( status, bytes.length );
    try ( OutputStream out = ex.getResponseBody() ) {
      out.write( bytes );
    }
  }

  @Override
  public void close() {
    server.stop( 0 );
  }

  /** Runs the mock on a fixed port for manual or Pan end-to-end checks. */
  public static void main( String[] args ) throws Exception {
    MockApi api = new MockApi( Integer.parseInt( args[ 0 ] ) );
    System.out.println( "Mock API on " + api.base() );
    Thread.currentThread().join();
  }
}
