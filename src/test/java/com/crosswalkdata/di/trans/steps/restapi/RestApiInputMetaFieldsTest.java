package com.crosswalkdata.di.trans.steps.restapi;

import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import org.pentaho.di.core.KettleClientEnvironment;
import org.pentaho.di.core.row.RowMeta;
import org.pentaho.di.core.row.RowMetaInterface;
import org.pentaho.di.core.row.ValueMetaInterface;
import org.pentaho.di.core.row.value.ValueMetaString;
import org.pentaho.di.core.variables.VariableSpace;
import org.pentaho.di.core.variables.Variables;
import org.pentaho.di.repository.Repository;
import org.pentaho.di.trans.step.StepMeta;
import org.pentaho.metastore.api.IMetaStore;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.junit.Assert.assertEquals;

/**
 * CWDI-473: the fields the step declares, through each way Kettle asks for them. From Kettle 11.1, TransMeta asks
 * through getFields(Bowl, ...), and BaseStepMeta's version of it declares nothing.
 *
 * Written with reflection so it compiles on every Kettle line; the Bowl case runs only where Bowl exists.
 */
public class RestApiInputMetaFieldsTest {

  // The configured fields, then the raw JSON and page number fields.
  private static final String[] EXPECTED = { "id", "amount", "raw_json", "page" };
  private static final int[] EXPECTED_TYPES = { ValueMetaInterface.TYPE_INTEGER, ValueMetaInterface.TYPE_NUMBER,
    ValueMetaInterface.TYPE_STRING, ValueMetaInterface.TYPE_INTEGER };

  @BeforeClass
  public static void init() throws Exception {
    KettleClientEnvironment.init();
  }

  private static RestApiInputMeta meta() {
    RestApiInputMeta m = new RestApiInputMeta();
    m.setDefault();
    m.setUrl( "https://api.example.com/orders" );
    m.setRecordsPath( "data" );
    m.setFields( new RestApiField[] {
      new RestApiField( "id", "id", ValueMetaInterface.TYPE_INTEGER ),
      new RestApiField( "amount", "totals.amount", ValueMetaInterface.TYPE_NUMBER ) } );
    m.setRawJsonField( "raw_json" );
    m.setPageNumberField( "page" );
    return m;
  }

  private static RowMetaInterface input() {
    RowMetaInterface row = new RowMeta();
    row.addValueMeta( new ValueMetaString( "ignored" ) ); // an input step starts a new stream
    return row;
  }

  private static void assertDeclared( RowMetaInterface row ) {
    assertEquals( Arrays.asList( EXPECTED ), Arrays.asList( row.getFieldNames() ) );
    for ( int i = 0; i < EXPECTED_TYPES.length; i++ ) {
      assertEquals( EXPECTED[ i ], EXPECTED_TYPES[ i ], row.getValueMeta( i ).getType() );
    }
  }

  @Test
  public void declaresItsFields() throws Exception {
    RowMetaInterface row = input();
    meta().getFields( row, "rest", null, null, new Variables(), null, null );
    assertDeclared( row );
  }

  @Test
  public void declaresItsFieldsWhenAskedWithABowl() throws Exception {
    Class<?> bowl;
    try {
      bowl = Class.forName( "org.pentaho.di.core.bowl.Bowl" );
    } catch ( ClassNotFoundException e ) {
      bowl = null;
    }
    Assume.assumeNotNull( bowl );
    Method withBowl;
    try {
      withBowl = RestApiInputMeta.class.getMethod( "getFields", bowl, RowMetaInterface.class, String.class,
        RowMetaInterface[].class, StepMeta.class, VariableSpace.class, Repository.class, IMetaStore.class );
    } catch ( NoSuchMethodException e ) {
      withBowl = null; // Kettle 10.2 has Bowl, but steps aren't asked with it there
    }
    Assume.assumeNotNull( withBowl );
    Object defaultBowl = Class.forName( "org.pentaho.di.core.bowl.DefaultBowl" ).getMethod( "getInstance" ).invoke( null );

    RowMetaInterface row = input();
    withBowl.invoke( meta(), defaultBowl, row, "rest", null, null, new Variables(), null, null );
    assertDeclared( row );
  }
}
