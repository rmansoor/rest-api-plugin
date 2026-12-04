package com.crosswalkdata.di.trans.steps.restapi;

import org.pentaho.di.core.CheckResult;
import org.pentaho.di.core.CheckResultInterface;
import org.pentaho.di.core.Const;
import org.pentaho.di.core.annotations.Step;
import org.pentaho.di.core.database.DatabaseMeta;
import org.pentaho.di.core.encryption.Encr;
import org.pentaho.di.core.exception.KettleException;
import org.pentaho.di.core.exception.KettlePluginException;
import org.pentaho.di.core.exception.KettleStepException;
import org.pentaho.di.core.exception.KettleXMLException;
import org.pentaho.di.core.injection.Injection;
import org.pentaho.di.core.injection.InjectionDeep;
import org.pentaho.di.core.injection.InjectionSupported;
import org.pentaho.di.core.row.RowMetaInterface;
import org.pentaho.di.core.row.ValueMetaInterface;
import org.pentaho.di.core.row.value.ValueMetaFactory;
import org.pentaho.di.core.row.value.ValueMetaInteger;
import org.pentaho.di.core.row.value.ValueMetaString;
import org.pentaho.di.core.variables.VariableSpace;
import org.pentaho.di.core.xml.XMLHandler;
import org.pentaho.di.i18n.BaseMessages;
import org.pentaho.di.repository.ObjectId;
import org.pentaho.di.repository.Repository;
import org.pentaho.di.trans.Trans;
import org.pentaho.di.trans.TransMeta;
import org.pentaho.di.trans.step.BaseStepMeta;
import org.pentaho.di.trans.step.StepDataInterface;
import org.pentaho.di.trans.step.StepInterface;
import org.pentaho.di.trans.step.StepMeta;
import org.pentaho.di.trans.step.StepMetaInterface;
import org.pentaho.metastore.api.IMetaStore;
import org.w3c.dom.Node;

import java.util.List;

/** Settings of the "REST API Input" step. Secrets are stored with PDI's password encoding unless they are variables. */
@Step(
  id = "RestApiInput",
  name = "RestApiInput.Name",
  description = "RestApiInput.Description",
  image = "com/crosswalkdata/di/trans/steps/restapi/rest-api-input.svg",
  categoryDescription = "i18n:org.pentaho.di.trans.step:BaseStep.Category.Input",
  i18nPackageName = "com.crosswalkdata.di.trans.steps.restapi",
  documentationUrl = "RestApiInput.DocumentationURL" )
@InjectionSupported( localizationPrefix = "RestApiInput.Injection.", groups = { "HEADERS", "PARAMETERS", "FIELDS" } )
public class RestApiInputMeta extends BaseStepMeta implements StepMetaInterface {

  private static final Class<?> PKG = RestApiInputMeta.class;

  @Injection( name = "URL" ) private String url;
  @Injection( name = "METHOD" ) private String method = "GET";
  @Injection( name = "BODY" ) private String body;
  @Injection( name = "RECORDS_PATH" ) private String recordsPath;

  @Injection( name = "HEADER_NAME", group = "HEADERS" ) private String[] headerNames = new String[ 0 ];
  @Injection( name = "HEADER_VALUE", group = "HEADERS" ) private String[] headerValues = new String[ 0 ];
  @Injection( name = "PARAMETER_NAME", group = "PARAMETERS" ) private String[] paramNames = new String[ 0 ];
  @Injection( name = "PARAMETER_VALUE", group = "PARAMETERS" ) private String[] paramValues = new String[ 0 ];

  @Injection( name = "AUTH_TYPE" ) private String authType = ApiClient.Auth.NONE.name();
  @Injection( name = "USERNAME" ) private String username;
  @Injection( name = "PASSWORD" ) private String password;
  @Injection( name = "TOKEN" ) private String token;
  @Injection( name = "API_KEY_HEADER" ) private String apiKeyHeader = "X-API-Key";
  @Injection( name = "API_KEY" ) private String apiKey;
  @Injection( name = "TOKEN_URL" ) private String tokenUrl;
  @Injection( name = "CLIENT_ID" ) private String clientId;
  @Injection( name = "CLIENT_SECRET" ) private String clientSecret;
  @Injection( name = "SCOPE" ) private String scope;

  @Injection( name = "PAGINATION" ) private String pagination = Paginator.Mode.NONE.name();
  @Injection( name = "PAGE_PARAMETER" ) private String pageParameter;
  @Injection( name = "FIRST_PAGE" ) private String firstPage;
  @Injection( name = "SIZE_PARAMETER" ) private String sizeParameter;
  @Injection( name = "PAGE_SIZE" ) private String pageSize;
  @Injection( name = "NEXT_PATH" ) private String nextPath;
  @Injection( name = "MAX_PAGES" ) private String maxPages;
  @Injection( name = "DELAY_MS" ) private String delayMillis;

  @Injection( name = "CONNECT_TIMEOUT" ) private String connectTimeout = "30";
  @Injection( name = "READ_TIMEOUT" ) private String readTimeout = "60";
  @Injection( name = "MAX_RETRIES" ) private String maxRetries = "3";

  @Injection( name = "RAW_JSON_FIELD" ) private String rawJsonField;
  @Injection( name = "PAGE_NUMBER_FIELD" ) private String pageNumberField;

  @InjectionDeep private RestApiField[] fields = new RestApiField[ 0 ];

  @Override
  public void setDefault() {
    method = "GET";
    authType = ApiClient.Auth.NONE.name();
    apiKeyHeader = "X-API-Key";
    pagination = Paginator.Mode.NONE.name();
    connectTimeout = "30";
    readTimeout = "60";
    maxRetries = "3";
    fields = new RestApiField[ 0 ];
    headerNames = headerValues = paramNames = paramValues = new String[ 0 ];
  }

  @Override
  public Object clone() {
    RestApiInputMeta copy = (RestApiInputMeta) super.clone();
    copy.headerNames = headerNames.clone();
    copy.headerValues = headerValues.clone();
    copy.paramNames = paramNames.clone();
    copy.paramValues = paramValues.clone();
    copy.fields = new RestApiField[ fields.length ];
    for ( int i = 0; i < fields.length; i++ ) {
      copy.fields[ i ] = fields[ i ].clone();
    }
    return copy;
  }

  public static ValueMetaInterface valueMeta( RestApiField field, String origin ) throws KettlePluginException {
    ValueMetaInterface v = ValueMetaFactory.createValueMeta( field.getName(), field.getType() );
    if ( !Const.isEmpty( field.getFormat() ) ) {
      v.setConversionMask( field.getFormat() );
    }
    v.setOrigin( origin );
    return v;
  }

  @Override
  public void getFields( RowMetaInterface row, String origin, RowMetaInterface[] info, StepMeta nextStep,
                         VariableSpace space, Repository repository, IMetaStore metaStore )
    throws KettleStepException {
    row.clear();
    try {
      for ( RestApiField f : fields ) {
        row.addValueMeta( valueMeta( f, origin ) );
      }
    } catch ( KettlePluginException e ) {
      throw new KettleStepException( e );
    }
    if ( !Const.isEmpty( rawJsonField ) ) {
      ValueMetaInterface v = new ValueMetaString( space.environmentSubstitute( rawJsonField ) );
      v.setOrigin( origin );
      row.addValueMeta( v );
    }
    if ( !Const.isEmpty( pageNumberField ) ) {
      ValueMetaInterface v = new ValueMetaInteger( space.environmentSubstitute( pageNumberField ) );
      v.setOrigin( origin );
      row.addValueMeta( v );
    }
  }

  /** The HTTP settings, with variables substituted and secrets decrypted. */
  public ApiClient.Settings clientSettings( VariableSpace space ) {
    ApiClient.Settings s = new ApiClient.Settings();
    s.auth = auth();
    s.username = space.environmentSubstitute( username );
    s.password = secret( space, password );
    s.token = secret( space, token );
    s.apiKeyHeader = space.environmentSubstitute( apiKeyHeader );
    s.apiKey = secret( space, apiKey );
    s.tokenUrl = space.environmentSubstitute( tokenUrl );
    s.clientId = space.environmentSubstitute( clientId );
    s.clientSecret = secret( space, clientSecret );
    s.scope = space.environmentSubstitute( scope );
    for ( int i = 0; i < headerNames.length; i++ ) {
      if ( !Const.isEmpty( headerNames[ i ] ) ) {
        s.headers.put( space.environmentSubstitute( headerNames[ i ] ),
          space.environmentSubstitute( i < headerValues.length ? headerValues[ i ] : "" ) );
      }
    }
    s.connectTimeoutSeconds = Const.toInt( space.environmentSubstitute( connectTimeout ), 30 );
    s.readTimeoutSeconds = Const.toInt( space.environmentSubstitute( readTimeout ), 60 );
    s.maxRetries = Const.toInt( space.environmentSubstitute( maxRetries ), 3 );
    return s;
  }

  /** The request and pagination settings, with variables substituted. */
  public Paginator.Settings pagingSettings( VariableSpace space ) {
    Paginator.Settings s = new Paginator.Settings();
    s.url = space.environmentSubstitute( url );
    s.method = Const.NVL( space.environmentSubstitute( method ), "GET" );
    s.body = space.environmentSubstitute( body );
    s.recordsPath = space.environmentSubstitute( recordsPath );
    for ( int i = 0; i < paramNames.length; i++ ) {
      if ( !Const.isEmpty( paramNames[ i ] ) ) {
        s.queryParams.put( space.environmentSubstitute( paramNames[ i ] ),
          space.environmentSubstitute( i < paramValues.length ? paramValues[ i ] : "" ) );
      }
    }
    s.mode = mode();
    s.pageParam = space.environmentSubstitute( pageParameter );
    s.firstPage = Const.toLong( space.environmentSubstitute( firstPage ), s.mode == Paginator.Mode.OFFSET ? 0 : 1 );
    s.sizeParam = space.environmentSubstitute( sizeParameter );
    s.pageSize = Const.toInt( space.environmentSubstitute( pageSize ), 0 );
    s.nextPath = space.environmentSubstitute( nextPath );
    s.maxPages = Const.toInt( space.environmentSubstitute( maxPages ), 0 );
    s.delayMillis = Const.toLong( space.environmentSubstitute( delayMillis ), 0 );
    return s;
  }

  ApiClient.Auth auth() {
    try {
      return ApiClient.Auth.valueOf( Const.NVL( authType, "NONE" ).trim().toUpperCase() );
    } catch ( IllegalArgumentException e ) {
      return null;
    }
  }

  Paginator.Mode mode() {
    try {
      return Paginator.Mode.valueOf( Const.NVL( pagination, "NONE" ).trim().toUpperCase() );
    } catch ( IllegalArgumentException e ) {
      return null;
    }
  }

  private static String secret( VariableSpace space, String value ) {
    return Encr.decryptPasswordOptionallyEncrypted( space.environmentSubstitute( value ) );
  }

  /** Problems that make the step unable to run, or null. */
  public String validate( VariableSpace space ) {
    if ( Const.isEmpty( space.environmentSubstitute( url ) ) ) {
      return BaseMessages.getString( PKG, "RestApiInput.Error.NoUrl" );
    }
    if ( auth() == null ) {
      return BaseMessages.getString( PKG, "RestApiInput.Error.Auth", authType );
    }
    Paginator.Mode m = mode();
    if ( m == null ) {
      return BaseMessages.getString( PKG, "RestApiInput.Error.Pagination", pagination );
    }
    if ( ( m == Paginator.Mode.PAGE_NUMBER || m == Paginator.Mode.OFFSET || m == Paginator.Mode.CURSOR )
      && Const.isEmpty( space.environmentSubstitute( pageParameter ) ) ) {
      return BaseMessages.getString( PKG, "RestApiInput.Error.PageParameter", m.name() );
    }
    if ( ( m == Paginator.Mode.CURSOR || m == Paginator.Mode.NEXT_URL )
      && Const.isEmpty( space.environmentSubstitute( nextPath ) ) ) {
      return BaseMessages.getString( PKG, "RestApiInput.Error.NextPath", m.name() );
    }
    if ( auth() == ApiClient.Auth.OAUTH2_CLIENT_CREDENTIALS
      && ( Const.isEmpty( space.environmentSubstitute( tokenUrl ) ) || Const.isEmpty( space.environmentSubstitute( clientId ) ) ) ) {
      return BaseMessages.getString( PKG, "RestApiInput.Error.OAuth" );
    }
    return null;
  }

  @Override
  public String getXML() {
    StringBuilder x = new StringBuilder( 1024 );
    tag( x, "url", url );
    tag( x, "method", method );
    tag( x, "body", body );
    tag( x, "records_path", recordsPath );
    tag( x, "auth_type", authType );
    tag( x, "username", username );
    tag( x, "password", Encr.encryptPasswordIfNotUsingVariables( password ) );
    tag( x, "token", Encr.encryptPasswordIfNotUsingVariables( token ) );
    tag( x, "api_key_header", apiKeyHeader );
    tag( x, "api_key", Encr.encryptPasswordIfNotUsingVariables( apiKey ) );
    tag( x, "token_url", tokenUrl );
    tag( x, "client_id", clientId );
    tag( x, "client_secret", Encr.encryptPasswordIfNotUsingVariables( clientSecret ) );
    tag( x, "scope", scope );
    tag( x, "pagination", pagination );
    tag( x, "page_parameter", pageParameter );
    tag( x, "first_page", firstPage );
    tag( x, "size_parameter", sizeParameter );
    tag( x, "page_size", pageSize );
    tag( x, "next_path", nextPath );
    tag( x, "max_pages", maxPages );
    tag( x, "delay_ms", delayMillis );
    tag( x, "connect_timeout", connectTimeout );
    tag( x, "read_timeout", readTimeout );
    tag( x, "max_retries", maxRetries );
    tag( x, "raw_json_field", rawJsonField );
    tag( x, "page_number_field", pageNumberField );
    x.append( "    <headers>" );
    for ( int i = 0; i < headerNames.length; i++ ) {
      x.append( "<header>" ).append( XMLHandler.addTagValue( "name", headerNames[ i ], false ) )
        .append( XMLHandler.addTagValue( "value", headerValues[ i ], false ) ).append( "</header>" );
    }
    x.append( "</headers>" ).append( Const.CR );
    x.append( "    <parameters>" );
    for ( int i = 0; i < paramNames.length; i++ ) {
      x.append( "<parameter>" ).append( XMLHandler.addTagValue( "name", paramNames[ i ], false ) )
        .append( XMLHandler.addTagValue( "value", paramValues[ i ], false ) ).append( "</parameter>" );
    }
    x.append( "</parameters>" ).append( Const.CR );
    x.append( "    <fields>" ).append( Const.CR );
    for ( RestApiField f : fields ) {
      x.append( "      <field>" ).append( XMLHandler.addTagValue( "name", f.getName(), false ) )
        .append( XMLHandler.addTagValue( "path", f.getPath(), false ) )
        .append( XMLHandler.addTagValue( "type", f.getTypeDesc(), false ) )
        .append( XMLHandler.addTagValue( "format", f.getFormat(), false ) ).append( "</field>" ).append( Const.CR );
    }
    x.append( "    </fields>" ).append( Const.CR );
    return x.toString();
  }

  private static void tag( StringBuilder x, String name, String value ) {
    x.append( "    " ).append( XMLHandler.addTagValue( name, value ) );
  }

  @Override
  public void loadXML( Node n, List<DatabaseMeta> databases, IMetaStore metaStore ) throws KettleXMLException {
    try {
      url = XMLHandler.getTagValue( n, "url" );
      method = Const.NVL( XMLHandler.getTagValue( n, "method" ), "GET" );
      body = XMLHandler.getTagValue( n, "body" );
      recordsPath = XMLHandler.getTagValue( n, "records_path" );
      authType = Const.NVL( XMLHandler.getTagValue( n, "auth_type" ), "NONE" );
      username = XMLHandler.getTagValue( n, "username" );
      password = Encr.decryptPasswordOptionallyEncrypted( XMLHandler.getTagValue( n, "password" ) );
      token = Encr.decryptPasswordOptionallyEncrypted( XMLHandler.getTagValue( n, "token" ) );
      apiKeyHeader = XMLHandler.getTagValue( n, "api_key_header" );
      apiKey = Encr.decryptPasswordOptionallyEncrypted( XMLHandler.getTagValue( n, "api_key" ) );
      tokenUrl = XMLHandler.getTagValue( n, "token_url" );
      clientId = XMLHandler.getTagValue( n, "client_id" );
      clientSecret = Encr.decryptPasswordOptionallyEncrypted( XMLHandler.getTagValue( n, "client_secret" ) );
      scope = XMLHandler.getTagValue( n, "scope" );
      pagination = Const.NVL( XMLHandler.getTagValue( n, "pagination" ), "NONE" );
      pageParameter = XMLHandler.getTagValue( n, "page_parameter" );
      firstPage = XMLHandler.getTagValue( n, "first_page" );
      sizeParameter = XMLHandler.getTagValue( n, "size_parameter" );
      pageSize = XMLHandler.getTagValue( n, "page_size" );
      nextPath = XMLHandler.getTagValue( n, "next_path" );
      maxPages = XMLHandler.getTagValue( n, "max_pages" );
      delayMillis = XMLHandler.getTagValue( n, "delay_ms" );
      connectTimeout = XMLHandler.getTagValue( n, "connect_timeout" );
      readTimeout = XMLHandler.getTagValue( n, "read_timeout" );
      maxRetries = XMLHandler.getTagValue( n, "max_retries" );
      rawJsonField = XMLHandler.getTagValue( n, "raw_json_field" );
      pageNumberField = XMLHandler.getTagValue( n, "page_number_field" );
      Node h = XMLHandler.getSubNode( n, "headers" );
      int hc = XMLHandler.countNodes( h, "header" );
      headerNames = new String[ hc ];
      headerValues = new String[ hc ];
      for ( int i = 0; i < hc; i++ ) {
        Node e = XMLHandler.getSubNodeByNr( h, "header", i );
        headerNames[ i ] = XMLHandler.getTagValue( e, "name" );
        headerValues[ i ] = XMLHandler.getTagValue( e, "value" );
      }
      Node p = XMLHandler.getSubNode( n, "parameters" );
      int pc = XMLHandler.countNodes( p, "parameter" );
      paramNames = new String[ pc ];
      paramValues = new String[ pc ];
      for ( int i = 0; i < pc; i++ ) {
        Node e = XMLHandler.getSubNodeByNr( p, "parameter", i );
        paramNames[ i ] = XMLHandler.getTagValue( e, "name" );
        paramValues[ i ] = XMLHandler.getTagValue( e, "value" );
      }
      Node f = XMLHandler.getSubNode( n, "fields" );
      int fc = XMLHandler.countNodes( f, "field" );
      fields = new RestApiField[ fc ];
      for ( int i = 0; i < fc; i++ ) {
        Node e = XMLHandler.getSubNodeByNr( f, "field", i );
        RestApiField field = new RestApiField();
        field.setName( XMLHandler.getTagValue( e, "name" ) );
        field.setPath( XMLHandler.getTagValue( e, "path" ) );
        field.setTypeDesc( XMLHandler.getTagValue( e, "type" ) );
        field.setFormat( XMLHandler.getTagValue( e, "format" ) );
        fields[ i ] = field;
      }
    } catch ( Exception e ) {
      throw new KettleXMLException( "Unable to load the REST API Input step from XML", e );
    }
  }

  private static final String[] SCALARS = { "url", "method", "body", "records_path", "auth_type", "username",
    "api_key_header", "token_url", "client_id", "scope", "pagination", "page_parameter", "first_page",
    "size_parameter", "page_size", "next_path", "max_pages", "delay_ms", "connect_timeout", "read_timeout",
    "max_retries", "raw_json_field", "page_number_field" };
  private static final String[] SECRETS = { "password", "token", "api_key", "client_secret" };

  @Override
  public void saveRep( Repository rep, IMetaStore metaStore, ObjectId transformationId, ObjectId stepId )
    throws KettleException {
    // reuse the XML form for scalar settings so repository and file stay identical
    Node node = XMLHandler.getSubNode( XMLHandler.loadXMLString( "<step>" + getXML() + "</step>" ), "step" );
    for ( String name : SCALARS ) {
      rep.saveStepAttribute( transformationId, stepId, name, XMLHandler.getTagValue( node, name ) );
    }
    for ( String name : SECRETS ) {
      rep.saveStepAttribute( transformationId, stepId, name, XMLHandler.getTagValue( node, name ) );
    }
    for ( int i = 0; i < headerNames.length; i++ ) {
      rep.saveStepAttribute( transformationId, stepId, i, "header_name", headerNames[ i ] );
      rep.saveStepAttribute( transformationId, stepId, i, "header_value", headerValues[ i ] );
    }
    for ( int i = 0; i < paramNames.length; i++ ) {
      rep.saveStepAttribute( transformationId, stepId, i, "parameter_name", paramNames[ i ] );
      rep.saveStepAttribute( transformationId, stepId, i, "parameter_value", paramValues[ i ] );
    }
    for ( int i = 0; i < fields.length; i++ ) {
      rep.saveStepAttribute( transformationId, stepId, i, "field_name", fields[ i ].getName() );
      rep.saveStepAttribute( transformationId, stepId, i, "field_path", fields[ i ].getPath() );
      rep.saveStepAttribute( transformationId, stepId, i, "field_type", fields[ i ].getTypeDesc() );
      rep.saveStepAttribute( transformationId, stepId, i, "field_format", fields[ i ].getFormat() );
    }
  }

  @Override
  public void readRep( Repository rep, IMetaStore metaStore, ObjectId stepId, List<DatabaseMeta> databases )
    throws KettleException {
    StringBuilder xml = new StringBuilder( "<step>" );
    for ( String name : SCALARS ) {
      xml.append( XMLHandler.addTagValue( name, rep.getStepAttributeString( stepId, name ) ) );
    }
    for ( String name : SECRETS ) {
      xml.append( XMLHandler.addTagValue( name, rep.getStepAttributeString( stepId, name ) ) );
    }
    xml.append( "<headers>" );
    for ( int i = 0; i < rep.countNrStepAttributes( stepId, "header_name" ); i++ ) {
      xml.append( "<header>" ).append( XMLHandler.addTagValue( "name", rep.getStepAttributeString( stepId, i, "header_name" ) ) )
        .append( XMLHandler.addTagValue( "value", rep.getStepAttributeString( stepId, i, "header_value" ) ) ).append( "</header>" );
    }
    xml.append( "</headers><parameters>" );
    for ( int i = 0; i < rep.countNrStepAttributes( stepId, "parameter_name" ); i++ ) {
      xml.append( "<parameter>" ).append( XMLHandler.addTagValue( "name", rep.getStepAttributeString( stepId, i, "parameter_name" ) ) )
        .append( XMLHandler.addTagValue( "value", rep.getStepAttributeString( stepId, i, "parameter_value" ) ) ).append( "</parameter>" );
    }
    xml.append( "</parameters><fields>" );
    for ( int i = 0; i < rep.countNrStepAttributes( stepId, "field_name" ); i++ ) {
      xml.append( "<field>" ).append( XMLHandler.addTagValue( "name", rep.getStepAttributeString( stepId, i, "field_name" ) ) )
        .append( XMLHandler.addTagValue( "path", rep.getStepAttributeString( stepId, i, "field_path" ) ) )
        .append( XMLHandler.addTagValue( "type", rep.getStepAttributeString( stepId, i, "field_type" ) ) )
        .append( XMLHandler.addTagValue( "format", rep.getStepAttributeString( stepId, i, "field_format" ) ) ).append( "</field>" );
    }
    xml.append( "</fields></step>" );
    loadXML( XMLHandler.getSubNode( XMLHandler.loadXMLString( xml.toString() ), "step" ), databases, metaStore );
  }

  @Override
  public void check( List<CheckResultInterface> remarks, TransMeta transMeta, StepMeta stepMeta,
                     RowMetaInterface prev, String[] input, String[] output, RowMetaInterface info,
                     VariableSpace space, Repository repository, IMetaStore metaStore ) {
    String problem = validate( space );
    remarks.add( new CheckResult( problem == null ? CheckResultInterface.TYPE_RESULT_OK
      : CheckResultInterface.TYPE_RESULT_ERROR, problem == null
      ? BaseMessages.getString( PKG, "RestApiInput.Check.Ok" ) : problem, stepMeta ) );
    if ( fields.length == 0 && Const.isEmpty( rawJsonField ) ) {
      remarks.add( new CheckResult( CheckResultInterface.TYPE_RESULT_ERROR,
        BaseMessages.getString( PKG, "RestApiInput.Check.NoFields" ), stepMeta ) );
    }
  }

  @Override
  public StepInterface getStep( StepMeta stepMeta, StepDataInterface data, int copyNr, TransMeta transMeta,
                                Trans trans ) {
    return new RestApiInput( stepMeta, data, copyNr, transMeta, trans );
  }

  @Override
  public StepDataInterface getStepData() {
    return new RestApiInputData();
  }

  @Override
  public String getDialogClassName() {
    return "com.crosswalkdata.di.ui.trans.steps.restapi.RestApiInputDialog";
  }

  // ---- accessors ----
  public String getUrl() { return url; }
  public void setUrl( String v ) { url = v; }
  public String getMethod() { return method; }
  public void setMethod( String v ) { method = v; }
  public String getBody() { return body; }
  public void setBody( String v ) { body = v; }
  public String getRecordsPath() { return recordsPath; }
  public void setRecordsPath( String v ) { recordsPath = v; }
  public String[] getHeaderNames() { return headerNames; }
  public String[] getHeaderValues() { return headerValues; }
  public void setHeaders( String[] names, String[] values ) { headerNames = names; headerValues = values; }
  public String[] getParamNames() { return paramNames; }
  public String[] getParamValues() { return paramValues; }
  public void setParams( String[] names, String[] values ) { paramNames = names; paramValues = values; }
  public String getAuthType() { return authType; }
  public void setAuthType( String v ) { authType = v; }
  public String getUsername() { return username; }
  public void setUsername( String v ) { username = v; }
  public String getPassword() { return password; }
  public void setPassword( String v ) { password = v; }
  public String getToken() { return token; }
  public void setToken( String v ) { token = v; }
  public String getApiKeyHeader() { return apiKeyHeader; }
  public void setApiKeyHeader( String v ) { apiKeyHeader = v; }
  public String getApiKey() { return apiKey; }
  public void setApiKey( String v ) { apiKey = v; }
  public String getTokenUrl() { return tokenUrl; }
  public void setTokenUrl( String v ) { tokenUrl = v; }
  public String getClientId() { return clientId; }
  public void setClientId( String v ) { clientId = v; }
  public String getClientSecret() { return clientSecret; }
  public void setClientSecret( String v ) { clientSecret = v; }
  public String getScope() { return scope; }
  public void setScope( String v ) { scope = v; }
  public String getPagination() { return pagination; }
  public void setPagination( String v ) { pagination = v; }
  public String getPageParameter() { return pageParameter; }
  public void setPageParameter( String v ) { pageParameter = v; }
  public String getFirstPage() { return firstPage; }
  public void setFirstPage( String v ) { firstPage = v; }
  public String getSizeParameter() { return sizeParameter; }
  public void setSizeParameter( String v ) { sizeParameter = v; }
  public String getPageSize() { return pageSize; }
  public void setPageSize( String v ) { pageSize = v; }
  public String getNextPath() { return nextPath; }
  public void setNextPath( String v ) { nextPath = v; }
  public String getMaxPages() { return maxPages; }
  public void setMaxPages( String v ) { maxPages = v; }
  public String getDelayMillis() { return delayMillis; }
  public void setDelayMillis( String v ) { delayMillis = v; }
  public String getConnectTimeout() { return connectTimeout; }
  public void setConnectTimeout( String v ) { connectTimeout = v; }
  public String getReadTimeout() { return readTimeout; }
  public void setReadTimeout( String v ) { readTimeout = v; }
  public String getMaxRetries() { return maxRetries; }
  public void setMaxRetries( String v ) { maxRetries = v; }
  public String getRawJsonField() { return rawJsonField; }
  public void setRawJsonField( String v ) { rawJsonField = v; }
  public String getPageNumberField() { return pageNumberField; }
  public void setPageNumberField( String v ) { pageNumberField = v; }
  public RestApiField[] getFields() { return fields; }
  public void setFields( RestApiField[] v ) { fields = v == null ? new RestApiField[ 0 ] : v; }
}
