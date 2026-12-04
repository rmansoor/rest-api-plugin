package com.crosswalkdata.di.trans.steps.restapi;

import org.pentaho.di.core.row.RowMetaInterface;
import org.pentaho.di.core.row.ValueMetaInterface;
import org.pentaho.di.core.row.value.ValueMetaString;
import org.pentaho.di.trans.step.BaseStepData;
import org.pentaho.di.trans.step.StepDataInterface;

/** Run-time state of one copy of the REST API Input step. */
public class RestApiInputData extends BaseStepData implements StepDataInterface {
  RowMetaInterface outputRowMeta;
  ValueMetaInterface[] targets;
  ValueMetaString[] textSources;
  Paginator paginator;
}
