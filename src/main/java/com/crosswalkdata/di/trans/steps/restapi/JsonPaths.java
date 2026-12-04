package com.crosswalkdata.di.trans.steps.restapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.MissingNode;

import java.util.ArrayList;
import java.util.List;

/**
 * Minimal path syntax for JSON responses: dot-separated names with optional array indexes, e.g.
 * {@code data.items}, {@code user.address.city}, {@code tags[0]}, {@code results[2].id}. A leading {@code $} or
 * {@code $.} is accepted; an empty path or {@code $} is the node itself.
 */
public final class JsonPaths {

  private JsonPaths() {
  }

  public static JsonNode get( JsonNode node, String path ) {
    if ( node == null ) {
      return MissingNode.getInstance();
    }
    String p = path == null ? "" : path.trim();
    if ( p.startsWith( "$" ) ) {
      p = p.substring( 1 );
    }
    if ( p.startsWith( "." ) ) {
      p = p.substring( 1 );
    }
    JsonNode current = node;
    for ( String part : split( p ) ) {
      if ( current == null || current.isMissingNode() || current.isNull() ) {
        return MissingNode.getInstance();
      }
      int bracket = part.indexOf( '[' );
      String name = bracket < 0 ? part : part.substring( 0, bracket );
      if ( !name.isEmpty() ) {
        current = current.path( name );
      }
      while ( bracket >= 0 ) {
        int close = part.indexOf( ']', bracket );
        if ( close < 0 ) {
          throw new IllegalArgumentException( "Unclosed [ in JSON path '" + path + "'" );
        }
        int index = Integer.parseInt( part.substring( bracket + 1, close ).trim() );
        current = current.path( index );
        bracket = part.indexOf( '[', close );
      }
    }
    return current;
  }

  /** The records of a page: the array at {@code path}, a single object as one record, or none. */
  public static List<JsonNode> records( JsonNode body, String path ) {
    JsonNode node = get( body, path );
    List<JsonNode> out = new ArrayList<>();
    if ( node.isArray() ) {
      node.forEach( out::add );
    } else if ( node.isObject() ) {
      out.add( node );
    }
    return out;
  }

  /** Text of a scalar node, or null for missing/null/empty. */
  public static String text( JsonNode node ) {
    if ( node == null || node.isMissingNode() || node.isNull() ) {
      return null;
    }
    String text = node.isValueNode() ? node.asText() : node.toString();
    return text.isEmpty() ? null : text;
  }

  private static List<String> split( String path ) {
    List<String> parts = new ArrayList<>();
    if ( path.isEmpty() ) {
      return parts;
    }
    for ( String part : path.split( "\\." ) ) {
      if ( !part.isEmpty() ) {
        parts.add( part );
      }
    }
    return parts;
  }
}
