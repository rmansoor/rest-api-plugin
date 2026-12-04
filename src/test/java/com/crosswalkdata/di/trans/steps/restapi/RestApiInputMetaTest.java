package com.crosswalkdata.di.trans.steps.restapi;

import org.junit.BeforeClass;
import org.junit.Test;
import org.pentaho.di.core.KettleClientEnvironment;
import org.pentaho.di.core.row.ValueMetaInterface;
import org.pentaho.di.core.row.value.ValueMetaBigNumber;
import org.pentaho.di.core.row.value.ValueMetaBoolean;
import org.pentaho.di.core.row.value.ValueMetaDate;
import org.pentaho.di.core.row.value.ValueMetaInteger;
import org.pentaho.di.core.row.value.ValueMetaString;
import org.pentaho.di.core.variables.Variables;
import org.pentaho.di.core.xml.XMLHandler;
import org.pentaho.metastore.api.IMetaStore;
import org.w3c.dom.Node;

import java.math.BigDecimal;
import java.util.Calendar;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class RestApiInputMetaTest {

  @BeforeClass
  public static void initKettle() throws Exception {
    KettleClientEnvironment.init();
  }

  @Test
  public void settingsSurviveXmlAndSecretsAreNotPlainText() throws Exception {
    RestApiInputMeta meta = new RestApiInputMeta();
    meta.setDefault();
    meta.setUrl( "https://api.example.com/v1/orders" );
    meta.setAuthType( "OAUTH2_CLIENT_CREDENTIALS" );
    meta.setTokenUrl( "https://auth.example.com/token" );
    meta.setClientId( "pdi" );
    meta.setClientSecret( "very-secret-value" );
    meta.setApiKey( "key-123456" );
    meta.setPagination( "CURSOR" );
    meta.setPageParameter( "cursor" );
    meta.setNextPath( "meta.next" );
    meta.setHeaders( new String[] { "X-Tenant" }, new String[] { "acme & co" } );
    meta.setParams( new String[] { "status" }, new String[] { "open" } );
    meta.setFields( new RestApiField[] { new RestApiField( "amount", "totals.amount", ValueMetaInterface.TYPE_BIGNUMBER ) } );

    String xml = meta.getXML();
    assertFalse( xml.contains( "very-secret-value" ) );
    assertFalse( xml.contains( "key-123456" ) );

    Node step = XMLHandler.getSubNode( XMLHandler.loadXMLString( "<step>" + xml + "</step>" ), "step" );
    RestApiInputMeta loaded = new RestApiInputMeta();
    loaded.loadXML( step, null, (IMetaStore) null );
    assertEquals( "very-secret-value", loaded.getClientSecret() );
    assertEquals( "CURSOR", loaded.getPagination() );
    assertEquals( "acme & co", loaded.getHeaderValues()[ 0 ] );
    assertEquals( "open", loaded.getParamValues()[ 0 ] );
    assertEquals( "totals.amount", loaded.getFields()[ 0 ].getPath() );
    assertNull( loaded.validate( new Variables() ) );
  }

  @Test
  public void incompleteSettingsAreReported() {
    RestApiInputMeta meta = new RestApiInputMeta();
    meta.setDefault();
    assertTrue( meta.validate( new Variables() ).contains( "URL" ) );
    meta.setUrl( "http://x" );
    meta.setPagination( "CURSOR" );
    assertTrue( meta.validate( new Variables() ).contains( "parameter" ) );
    meta.setPageParameter( "cursor" );
    assertTrue( meta.validate( new Variables() ).contains( "path" ) );
  }

  @Test
  public void jsonValuesConvertToPdiTypes() throws Exception {
    com.fasterxml.jackson.databind.JsonNode n = ApiClient.JSON.readTree(
      "{\"id\":42,\"price\":19.90,\"ok\":true,\"when\":\"03/12/2026\",\"tags\":[\"a\",\"b\"],\"n\":null}" );
    ValueMetaString text = new ValueMetaString( "t" );
    assertEquals( 42L, RestApiInput.convert( n.path( "id" ), new ValueMetaInteger( "id" ), text ) );
    assertEquals( new BigDecimal( "19.90" ), RestApiInput.convert( n.path( "price" ), new ValueMetaBigNumber( "p" ), text ) );
    assertEquals( true, RestApiInput.convert( n.path( "ok" ), new ValueMetaBoolean( "ok" ), text ) );
    assertEquals( "[\"a\",\"b\"]", RestApiInput.convert( n.path( "tags" ), new ValueMetaString( "tags" ), text ) );
    assertNull( RestApiInput.convert( n.path( "n" ), new ValueMetaString( "n" ), text ) );
    assertNull( RestApiInput.convert( n.path( "missing" ), new ValueMetaInteger( "m" ), text ) );
    ValueMetaString masked = new ValueMetaString( "when" );
    masked.setConversionMask( "dd/MM/yyyy" );
    Calendar c = Calendar.getInstance();
    c.clear();
    c.set( 2026, Calendar.DECEMBER, 3 );
    assertEquals( c.getTime(), RestApiInput.convert( n.path( "when" ), new ValueMetaDate( "when" ), masked ) );
    assertEquals( "numbers in text are parsed", 7L,
      RestApiInput.convert( ApiClient.JSON.readTree( "\"7\"" ), new ValueMetaInteger( "x" ), text ) );
  }
}
