package com.crosswalkdata.di.ui.trans.steps.restapi;

import com.crosswalkdata.di.trans.steps.restapi.RestApiField;
import com.crosswalkdata.di.trans.steps.restapi.RestApiInputMeta;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.CCombo;
import org.eclipse.swt.custom.CTabFolder;
import org.eclipse.swt.custom.CTabItem;
import org.eclipse.swt.events.ModifyListener;
import org.eclipse.swt.events.ShellAdapter;
import org.eclipse.swt.events.ShellEvent;
import org.eclipse.swt.layout.FormAttachment;
import org.eclipse.swt.layout.FormData;
import org.eclipse.swt.layout.FormLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.TableItem;
import org.eclipse.swt.widgets.Text;
import org.pentaho.di.core.Const;
import org.pentaho.di.core.row.value.ValueMetaFactory;
import org.pentaho.di.i18n.BaseMessages;
import org.pentaho.di.trans.TransMeta;
import org.pentaho.di.trans.step.BaseStepMeta;
import org.pentaho.di.trans.step.StepDialogInterface;
import org.pentaho.di.ui.core.widget.ColumnInfo;
import org.pentaho.di.ui.core.widget.PasswordTextVar;
import org.pentaho.di.ui.core.widget.TableView;
import org.pentaho.di.ui.core.widget.TextVar;
import org.pentaho.di.ui.trans.step.BaseStepDialog;

import java.util.ArrayList;
import java.util.List;

/** Settings dialog of the "REST API Input" step, with General, Authentication, Pagination, Headers and Fields tabs. */
public class RestApiInputDialog extends BaseStepDialog implements StepDialogInterface {

  private static final Class<?> PKG = RestApiInputMeta.class;
  private static final String[] AUTH = { "NONE", "BASIC", "BEARER", "API_KEY", "OAUTH2_CLIENT_CREDENTIALS" };
  private static final String[] PAGING = { "NONE", "PAGE_NUMBER", "OFFSET", "CURSOR", "NEXT_URL", "LINK_HEADER" };

  private final RestApiInputMeta input;
  private ModifyListener lsMod;
  private TextVar wUrl, wBody, wRecordsPath, wConnect, wRead, wRetries, wRawJson, wPageNumber;
  private CCombo wMethod, wAuth, wPaging;
  private TextVar wUser, wApiKeyHeader, wTokenUrl, wClientId, wScope;
  private PasswordTextVar wPassword, wToken, wApiKey, wClientSecret;
  private TextVar wPageParam, wFirstPage, wSizeParam, wPageSize, wNextPath, wMaxPages, wDelay;
  private TableView wHeaders, wParams, wFields;

  public RestApiInputDialog( Shell parent, Object in, TransMeta transMeta, String stepname ) {
    super( parent, (BaseStepMeta) in, transMeta, stepname );
    input = (RestApiInputMeta) in;
  }

  private static String msg( String key ) {
    return BaseMessages.getString( PKG, key );
  }

  @Override
  public String open() {
    Shell parent = getParent();
    Display display = parent.getDisplay();
    shell = new Shell( parent, SWT.DIALOG_TRIM | SWT.RESIZE | SWT.MIN | SWT.MAX );
    props.setLook( shell );
    setShellImage( shell, input );
    lsMod = e -> input.setChanged();
    changed = input.hasChanged();
    FormLayout layout = new FormLayout();
    layout.marginWidth = Const.FORM_MARGIN;
    layout.marginHeight = Const.FORM_MARGIN;
    shell.setLayout( layout );
    shell.setText( msg( "RestApiInputDialog.Shell.Title" ) );
    int margin = Const.MARGIN;

    FormRows top = new FormRows( shell, props, null );
    wStepname = top.row( msg( "System.Label.StepName" ), new Text( shell, SWT.SINGLE | SWT.LEFT | SWT.BORDER ) );
    wStepname.setText( stepname );
    wStepname.addModifyListener( lsMod );

    wOK = new Button( shell, SWT.PUSH );
    wOK.setText( msg( "System.Button.OK" ) );
    wCancel = new Button( shell, SWT.PUSH );
    wCancel.setText( msg( "System.Button.Cancel" ) );
    setButtonPositions( new Button[] { wOK, wCancel }, margin, null );
    org.eclipse.swt.widgets.Control wLicense = com.crosswalkdata.di.trans.steps.restapi.LicenseBanner.above( shell, wOK, margin );

    CTabFolder tabs = new CTabFolder( shell, SWT.BORDER );
    props.setLook( tabs, PropsUI_WIDGET_STYLE_TAB );
    FormData fdTabs = new FormData();
    fdTabs.left = new FormAttachment( 0, 0 );
    fdTabs.top = new FormAttachment( wStepname, margin * 2 );
    fdTabs.right = new FormAttachment( 100, 0 );
    fdTabs.bottom = new FormAttachment( wLicense, -margin * 2 );
    tabs.setLayoutData( fdTabs );

    // General
    Composite general = tab( tabs, "RestApiInputDialog.Tab.General" );
    FormRows g = new FormRows( general, props, null );
    wUrl = g.row( msg( "RestApiInputDialog.Url.Label" ), textVar( general ) );
    wMethod = g.row( msg( "RestApiInputDialog.Method.Label" ), combo( general, new String[] { "GET", "POST" } ) );
    wBody = g.row( msg( "RestApiInputDialog.Body.Label" ), textVar( general ) );
    wRecordsPath = g.row( msg( "RestApiInputDialog.RecordsPath.Label" ), textVar( general ) );
    wRecordsPath.setToolTipText( msg( "RestApiInputDialog.RecordsPath.Tooltip" ) );
    wConnect = g.row( msg( "RestApiInputDialog.ConnectTimeout.Label" ), textVar( general ) );
    wRead = g.row( msg( "RestApiInputDialog.ReadTimeout.Label" ), textVar( general ) );
    wRetries = g.row( msg( "RestApiInputDialog.MaxRetries.Label" ), textVar( general ) );
    wRawJson = g.row( msg( "RestApiInputDialog.RawJson.Label" ), textVar( general ) );
    wPageNumber = g.row( msg( "RestApiInputDialog.PageNumber.Label" ), textVar( general ) );

    // Authentication
    Composite auth = tab( tabs, "RestApiInputDialog.Tab.Auth" );
    FormRows a = new FormRows( auth, props, null );
    wAuth = a.row( msg( "RestApiInputDialog.Auth.Label" ), combo( auth, AUTH ) );
    wUser = a.row( msg( "RestApiInputDialog.Username.Label" ), textVar( auth ) );
    wPassword = a.row( msg( "RestApiInputDialog.Password.Label" ), password( auth ) );
    wToken = a.row( msg( "RestApiInputDialog.Token.Label" ), password( auth ) );
    wApiKeyHeader = a.row( msg( "RestApiInputDialog.ApiKeyHeader.Label" ), textVar( auth ) );
    wApiKey = a.row( msg( "RestApiInputDialog.ApiKey.Label" ), password( auth ) );
    wTokenUrl = a.row( msg( "RestApiInputDialog.TokenUrl.Label" ), textVar( auth ) );
    wClientId = a.row( msg( "RestApiInputDialog.ClientId.Label" ), textVar( auth ) );
    wClientSecret = a.row( msg( "RestApiInputDialog.ClientSecret.Label" ), password( auth ) );
    wScope = a.row( msg( "RestApiInputDialog.Scope.Label" ), textVar( auth ) );
    wAuth.addListener( SWT.Selection, e -> enableAuth() );

    // Pagination
    Composite paging = tab( tabs, "RestApiInputDialog.Tab.Pagination" );
    FormRows p = new FormRows( paging, props, null );
    wPaging = p.row( msg( "RestApiInputDialog.Pagination.Label" ), combo( paging, PAGING ) );
    wPageParam = p.row( msg( "RestApiInputDialog.PageParameter.Label" ), textVar( paging ) );
    wFirstPage = p.row( msg( "RestApiInputDialog.FirstPage.Label" ), textVar( paging ) );
    wSizeParam = p.row( msg( "RestApiInputDialog.SizeParameter.Label" ), textVar( paging ) );
    wPageSize = p.row( msg( "RestApiInputDialog.PageSize.Label" ), textVar( paging ) );
    wNextPath = p.row( msg( "RestApiInputDialog.NextPath.Label" ), textVar( paging ) );
    wMaxPages = p.row( msg( "RestApiInputDialog.MaxPages.Label" ), textVar( paging ) );
    wDelay = p.row( msg( "RestApiInputDialog.Delay.Label" ), textVar( paging ) );
    Label help = new Label( paging, SWT.LEFT | SWT.WRAP );
    help.setText( msg( "RestApiInputDialog.PaginationHelp" ) );
    props.setLook( help );
    FormData fdHelp = new FormData();
    fdHelp.left = new FormAttachment( 0, 0 );
    fdHelp.right = new FormAttachment( 100, 0 );
    fdHelp.top = new FormAttachment( p.last(), margin * 3 );
    help.setLayoutData( fdHelp );
    wPaging.addListener( SWT.Selection, e -> enablePaging() );

    // Headers and parameters
    Composite hp = tab( tabs, "RestApiInputDialog.Tab.Headers" );
    wHeaders = table( hp, new ColumnInfo[] { col( "RestApiInputDialog.Headers.Name" ),
      col( "RestApiInputDialog.Headers.Value" ) }, input.getHeaderNames().length, null, 50 );
    wParams = table( hp, new ColumnInfo[] { col( "RestApiInputDialog.Params.Name" ),
      col( "RestApiInputDialog.Params.Value" ) }, input.getParamNames().length, wHeaders, 100 );

    // Fields
    Composite fields = tab( tabs, "RestApiInputDialog.Tab.Fields" );
    wFields = table( fields, new ColumnInfo[] { col( "RestApiInputDialog.Fields.Name" ),
      col( "RestApiInputDialog.Fields.Path" ),
      new ColumnInfo( msg( "RestApiInputDialog.Fields.Type" ), ColumnInfo.COLUMN_TYPE_CCOMBO,
        ValueMetaFactory.getValueMetaNames(), true ),
      new ColumnInfo( msg( "RestApiInputDialog.Fields.Format" ), ColumnInfo.COLUMN_TYPE_FORMAT, 3 ) },
      input.getFields().length, null, 100 );

    tabs.setSelection( 0 );
    wOK.addListener( SWT.Selection, e -> ok() );
    wCancel.addListener( SWT.Selection, e -> cancel() );
    shell.addShellListener( new ShellAdapter() {
      @Override
      public void shellClosed( ShellEvent e ) {
        cancel();
      }
    } );
    populate();
    setSize();
    input.setChanged( changed );
    shell.open();
    while ( !shell.isDisposed() ) {
      if ( !display.readAndDispatch() ) {
        display.sleep();
      }
    }
    return stepname;
  }

  private static final int PropsUI_WIDGET_STYLE_TAB = org.pentaho.di.ui.core.PropsUI.WIDGET_STYLE_TAB;

  private Composite tab( CTabFolder folder, String key ) {
    CTabItem item = new CTabItem( folder, SWT.NONE );
    item.setText( msg( key ) );
    Composite c = new Composite( folder, SWT.NONE );
    props.setLook( c );
    FormLayout fl = new FormLayout();
    fl.marginWidth = Const.FORM_MARGIN;
    fl.marginHeight = Const.FORM_MARGIN;
    c.setLayout( fl );
    item.setControl( c );
    return c;
  }

  private TextVar textVar( Composite parent ) {
    TextVar t = new TextVar( transMeta, parent, SWT.SINGLE | SWT.LEFT | SWT.BORDER );
    t.addModifyListener( lsMod );
    return t;
  }

  private PasswordTextVar password( Composite parent ) {
    PasswordTextVar t = new PasswordTextVar( transMeta, parent, SWT.SINGLE | SWT.LEFT | SWT.BORDER );
    t.addModifyListener( lsMod );
    return t;
  }

  private CCombo combo( Composite parent, String[] items ) {
    CCombo c = new CCombo( parent, SWT.BORDER | SWT.READ_ONLY );
    c.setItems( items );
    c.addModifyListener( lsMod );
    return c;
  }

  private ColumnInfo col( String key ) {
    ColumnInfo c = new ColumnInfo( msg( key ), ColumnInfo.COLUMN_TYPE_TEXT, false );
    c.setUsingVariables( true );
    return c;
  }

  private TableView table( Composite parent, ColumnInfo[] columns, int rows, Control above, int bottomPct ) {
    TableView t = new TableView( transMeta, parent, SWT.BORDER | SWT.FULL_SELECTION | SWT.MULTI, columns,
      Math.max( rows, 1 ), lsMod, props );
    FormData fd = new FormData();
    fd.left = new FormAttachment( 0, 0 );
    fd.right = new FormAttachment( 100, 0 );
    fd.top = above == null ? new FormAttachment( 0, 0 ) : new FormAttachment( above, Const.MARGIN * 2 );
    fd.bottom = new FormAttachment( bottomPct, 0 );
    t.setLayoutData( fd );
    return t;
  }

  private void enableAuth() {
    String a = wAuth.getText();
    wUser.setEnabled( "BASIC".equals( a ) );
    wPassword.setEnabled( "BASIC".equals( a ) );
    wToken.setEnabled( "BEARER".equals( a ) );
    wApiKeyHeader.setEnabled( "API_KEY".equals( a ) );
    wApiKey.setEnabled( "API_KEY".equals( a ) );
    boolean oauth = "OAUTH2_CLIENT_CREDENTIALS".equals( a );
    wTokenUrl.setEnabled( oauth );
    wClientId.setEnabled( oauth );
    wClientSecret.setEnabled( oauth );
    wScope.setEnabled( oauth );
  }

  private void enablePaging() {
    String m = wPaging.getText();
    boolean counted = "PAGE_NUMBER".equals( m ) || "OFFSET".equals( m );
    wPageParam.setEnabled( counted || "CURSOR".equals( m ) );
    wFirstPage.setEnabled( counted );
    wSizeParam.setEnabled( counted || "CURSOR".equals( m ) );
    wPageSize.setEnabled( counted || "CURSOR".equals( m ) );
    wNextPath.setEnabled( "CURSOR".equals( m ) || "NEXT_URL".equals( m ) );
    boolean any = !"NONE".equals( m );
    wMaxPages.setEnabled( any );
    wDelay.setEnabled( any );
  }

  private static String nv( String s ) {
    return Const.NVL( s, "" );
  }

  private void populate() {
    wStepname.selectAll();
    wUrl.setText( nv( input.getUrl() ) );
    wMethod.setText( Const.NVL( input.getMethod(), "GET" ) );
    wBody.setText( nv( input.getBody() ) );
    wRecordsPath.setText( nv( input.getRecordsPath() ) );
    wConnect.setText( nv( input.getConnectTimeout() ) );
    wRead.setText( nv( input.getReadTimeout() ) );
    wRetries.setText( nv( input.getMaxRetries() ) );
    wRawJson.setText( nv( input.getRawJsonField() ) );
    wPageNumber.setText( nv( input.getPageNumberField() ) );
    wAuth.setText( Const.NVL( input.getAuthType(), "NONE" ) );
    wUser.setText( nv( input.getUsername() ) );
    wPassword.setText( nv( input.getPassword() ) );
    wToken.setText( nv( input.getToken() ) );
    wApiKeyHeader.setText( nv( input.getApiKeyHeader() ) );
    wApiKey.setText( nv( input.getApiKey() ) );
    wTokenUrl.setText( nv( input.getTokenUrl() ) );
    wClientId.setText( nv( input.getClientId() ) );
    wClientSecret.setText( nv( input.getClientSecret() ) );
    wScope.setText( nv( input.getScope() ) );
    wPaging.setText( Const.NVL( input.getPagination(), "NONE" ) );
    wPageParam.setText( nv( input.getPageParameter() ) );
    wFirstPage.setText( nv( input.getFirstPage() ) );
    wSizeParam.setText( nv( input.getSizeParameter() ) );
    wPageSize.setText( nv( input.getPageSize() ) );
    wNextPath.setText( nv( input.getNextPath() ) );
    wMaxPages.setText( nv( input.getMaxPages() ) );
    wDelay.setText( nv( input.getDelayMillis() ) );
    fill( wHeaders, input.getHeaderNames(), input.getHeaderValues() );
    fill( wParams, input.getParamNames(), input.getParamValues() );
    wFields.removeAll();
    for ( RestApiField f : input.getFields() ) {
      wFields.add( nv( f.getName() ), nv( f.getPath() ), f.getTypeDesc(), nv( f.getFormat() ) );
    }
    tidy( wFields );
    enableAuth();
    enablePaging();
  }

  private static void fill( TableView t, String[] names, String[] values ) {
    t.removeAll();
    for ( int i = 0; i < names.length; i++ ) {
      t.add( nv( names[ i ] ), i < values.length ? nv( values[ i ] ) : "" );
    }
    tidy( t );
  }

  private static void tidy( TableView t ) {
    t.removeEmptyRows();
    t.setRowNums();
    t.optWidth( true );
  }

  private static String[][] pairs( TableView t ) {
    List<String> names = new ArrayList<>();
    List<String> values = new ArrayList<>();
    for ( int i = 0; i < t.nrNonEmpty(); i++ ) {
      TableItem item = t.getNonEmpty( i );
      names.add( item.getText( 1 ) );
      values.add( item.getText( 2 ) );
    }
    return new String[][] { names.toArray( new String[ 0 ] ), values.toArray( new String[ 0 ] ) };
  }

  private void ok() {
    if ( Const.isEmpty( wStepname.getText() ) ) {
      return;
    }
    stepname = wStepname.getText();
    input.setUrl( wUrl.getText() );
    input.setMethod( wMethod.getText() );
    input.setBody( wBody.getText() );
    input.setRecordsPath( wRecordsPath.getText() );
    input.setConnectTimeout( wConnect.getText() );
    input.setReadTimeout( wRead.getText() );
    input.setMaxRetries( wRetries.getText() );
    input.setRawJsonField( wRawJson.getText() );
    input.setPageNumberField( wPageNumber.getText() );
    input.setAuthType( wAuth.getText() );
    input.setUsername( wUser.getText() );
    input.setPassword( wPassword.getText() );
    input.setToken( wToken.getText() );
    input.setApiKeyHeader( wApiKeyHeader.getText() );
    input.setApiKey( wApiKey.getText() );
    input.setTokenUrl( wTokenUrl.getText() );
    input.setClientId( wClientId.getText() );
    input.setClientSecret( wClientSecret.getText() );
    input.setScope( wScope.getText() );
    input.setPagination( wPaging.getText() );
    input.setPageParameter( wPageParam.getText() );
    input.setFirstPage( wFirstPage.getText() );
    input.setSizeParameter( wSizeParam.getText() );
    input.setPageSize( wPageSize.getText() );
    input.setNextPath( wNextPath.getText() );
    input.setMaxPages( wMaxPages.getText() );
    input.setDelayMillis( wDelay.getText() );
    String[][] h = pairs( wHeaders );
    input.setHeaders( h[ 0 ], h[ 1 ] );
    String[][] q = pairs( wParams );
    input.setParams( q[ 0 ], q[ 1 ] );
    List<RestApiField> fields = new ArrayList<>();
    for ( int i = 0; i < wFields.nrNonEmpty(); i++ ) {
      TableItem item = wFields.getNonEmpty( i );
      RestApiField f = new RestApiField();
      f.setName( item.getText( 1 ) );
      f.setPath( item.getText( 2 ) );
      f.setTypeDesc( item.getText( 3 ) );
      f.setFormat( item.getText( 4 ) );
      fields.add( f );
    }
    input.setFields( fields.toArray( new RestApiField[ 0 ] ) );
    input.setChanged();
    dispose();
  }

  private void cancel() {
    stepname = null;
    input.setChanged( changed );
    dispose();
  }
}
