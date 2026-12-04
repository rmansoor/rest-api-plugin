package com.crosswalkdata.di.trans.steps.restapi;

import org.pentaho.di.core.injection.Injection;
import org.pentaho.di.core.row.ValueMetaInterface;
import org.pentaho.di.core.row.value.ValueMetaFactory;

/** An output field: where it is in each JSON record, and its PDI type. */
public class RestApiField implements Cloneable {

  @Injection( name = "FIELD_NAME", group = "FIELDS" )
  private String name;

  /** Path within a record, e.g. {@code id}, {@code customer.address.city}, {@code tags[0]}. */
  @Injection( name = "FIELD_PATH", group = "FIELDS" )
  private String path;

  private int type = ValueMetaInterface.TYPE_STRING;

  @Injection( name = "FIELD_FORMAT", group = "FIELDS" )
  private String format;

  public RestApiField() {
  }

  public RestApiField( String name, String path, int type ) {
    this.name = name;
    this.path = path;
    this.type = type;
  }

  public String getName() {
    return name;
  }

  public void setName( String name ) {
    this.name = name;
  }

  public String getPath() {
    return path;
  }

  public void setPath( String path ) {
    this.path = path;
  }

  public int getType() {
    return type;
  }

  public void setType( int type ) {
    this.type = type;
  }

  public String getTypeDesc() {
    return ValueMetaFactory.getValueMetaName( type );
  }

  @Injection( name = "FIELD_TYPE", group = "FIELDS" )
  public void setTypeDesc( String desc ) {
    int id = ValueMetaFactory.getIdForValueMeta( desc );
    type = id == ValueMetaInterface.TYPE_NONE ? ValueMetaInterface.TYPE_STRING : id;
  }

  public String getFormat() {
    return format;
  }

  public void setFormat( String format ) {
    this.format = format;
  }

  @Override
  public RestApiField clone() {
    try {
      return (RestApiField) super.clone();
    } catch ( CloneNotSupportedException e ) {
      throw new IllegalStateException( e );
    }
  }
}
