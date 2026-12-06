package com.crosswalkdata.di.trans.steps.restapi;

import com.fasterxml.jackson.databind.JsonNode;
import org.pentaho.di.core.exception.KettleException;
import org.pentaho.di.core.row.RowDataUtil;
import org.pentaho.di.core.row.RowMeta;
import org.pentaho.di.core.row.ValueMetaInterface;
import org.pentaho.di.core.row.value.ValueMetaString;
import org.pentaho.di.trans.Trans;
import org.pentaho.di.trans.TransMeta;
import org.pentaho.di.trans.step.BaseStep;
import org.pentaho.di.trans.step.StepDataInterface;
import org.pentaho.di.trans.step.StepInterface;
import org.pentaho.di.trans.step.StepMeta;
import org.pentaho.di.trans.step.StepMetaInterface;

import java.io.IOException;

/** Calls a REST API page by page and emits one row per record. */
public class RestApiInput extends BaseStep implements StepInterface {

  /** The license allowance for this execution (CWDI-162). */
  private PreviewCap previewCap = PreviewCap.NONE;

  private RestApiInputMeta meta;
  private RestApiInputData data;

  public RestApiInput( StepMeta stepMeta, StepDataInterface sdi, int copyNr, TransMeta transMeta, Trans trans ) {
    super( stepMeta, sdi, copyNr, transMeta, trans );
  }

  @Override
  public boolean init( StepMetaInterface smi, StepDataInterface sdi ) {
    meta = (RestApiInputMeta) smi;
    data = (RestApiInputData) sdi;
    // License gate first: no connection, request or other side effect happens before it allows the run.
    try {
      previewCap = PreviewCap.start( this );
    } catch ( org.pentaho.di.core.exception.KettleException denied ) {
      logError( denied.getMessage() );
      setErrors( 1 );
      return false;
    }
    if ( !super.init( smi, sdi ) ) {
      return false;
    }
    String problem = meta.validate( this );
    if ( problem != null ) {
      logError( problem );
      return false;
    }
    return true;
  }

  @Override
  public boolean processRow( StepMetaInterface smi, StepDataInterface sdi ) throws KettleException {
    if ( previewCap.reached() ) {
      setOutputDone(); // an input step: no more API calls once the capped preview has its rows
      return false;
    }
    if ( first ) {
      first = false;
      data.outputRowMeta = new RowMeta();
      meta.getFields( data.outputRowMeta, getStepname(), null, null, this, repository, metaStore );
      RestApiField[] fields = meta.getFields();
      data.targets = new ValueMetaInterface[ fields.length ];
      data.textSources = new ValueMetaString[ fields.length ];
      for ( int i = 0; i < fields.length; i++ ) {
        data.targets[ i ] = data.outputRowMeta.getValueMeta( i );
        ValueMetaString text = new ValueMetaString( fields[ i ].getName() );
        text.setConversionMask( fields[ i ].getFormat() );
        data.textSources[ i ] = text;
      }
      data.paginator = new Paginator( new ApiClient( meta.clientSettings( this ) ), meta.pagingSettings( this ) );
    }
    try {
      Paginator.Page page = data.paginator.next();
      if ( page == null || isStopped() ) {
        setOutputDone();
        return false;
      }
      if ( log.isDetailed() ) {
        logDetailed( "Page " + page.number + ": " + page.records.size() + " records" );
      }
      for ( JsonNode record : page.records ) {
        putRow( data.outputRowMeta, row( record, page.number ) );
        incrementLinesInput();
      }
      return true;
    } catch ( IOException e ) {
      throw new KettleException( e.getMessage(), e );
    }
  }

  private Object[] row( JsonNode record, int pageNumber ) throws KettleException {
    RestApiField[] fields = meta.getFields();
    Object[] out = RowDataUtil.allocateRowData( data.outputRowMeta.size() );
    for ( int i = 0; i < fields.length; i++ ) {
      out[ i ] = convert( JsonPaths.get( record, fields[ i ].getPath() ), data.targets[ i ], data.textSources[ i ] );
    }
    int next = fields.length;
    if ( !org.pentaho.di.core.Const.isEmpty( meta.getRawJsonField() ) ) {
      out[ next++ ] = record.toString();
    }
    if ( !org.pentaho.di.core.Const.isEmpty( meta.getPageNumberField() ) ) {
      out[ next ] = (long) pageNumber;
    }
    return out;
  }

  /** JSON value to PDI value: numbers and booleans directly, everything else through PDI's text conversion. */
  static Object convert( JsonNode node, ValueMetaInterface target, ValueMetaString text ) throws KettleException {
    if ( node == null || node.isMissingNode() || node.isNull() ) {
      return null;
    }
    switch ( target.getType() ) {
      case ValueMetaInterface.TYPE_INTEGER:
        if ( node.isIntegralNumber() ) {
          return node.asLong();
        }
        break;
      case ValueMetaInterface.TYPE_NUMBER:
        if ( node.isNumber() ) {
          return node.asDouble();
        }
        break;
      case ValueMetaInterface.TYPE_BIGNUMBER:
        if ( node.isNumber() ) {
          return node.decimalValue();
        }
        break;
      case ValueMetaInterface.TYPE_BOOLEAN:
        if ( node.isBoolean() ) {
          return node.asBoolean();
        }
        break;
      case ValueMetaInterface.TYPE_STRING:
        return JsonPaths.text( node );
      default:
        break;
    }
    String value = JsonPaths.text( node );
    return value == null ? null : target.convertData( text, value );
  }

  /** Not-licensed preview (CWDI-162): at most PluginLicense.PREVIEW_ROWS rows leave this step. */
  @Override
  public void putRow( org.pentaho.di.core.row.RowMetaInterface rowMeta, Object[] row )
    throws org.pentaho.di.core.exception.KettleStepException {
    if ( previewCap.admit() ) {
      super.putRow( rowMeta, row );
    }
  }
}
