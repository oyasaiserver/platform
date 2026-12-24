// https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/all_alert_contacts
// generated from terraform resource schema

import { Construct } from 'constructs';
import * as cdktf from 'cdktf';

// Configuration

export interface DataUptimerobotAllAlertContactsConfig extends cdktf.TerraformMetaArguments {
  /**
  * Optional exact alert contact name filter.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/all_alert_contacts#name DataUptimerobotAllAlertContacts#name}
  */
  readonly name?: string;
  /**
  * Optional filter for contacts from notify-only groups.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/all_alert_contacts#notify_only DataUptimerobotAllAlertContacts#notify_only}
  */
  readonly notifyOnly?: boolean | cdktf.IResolvable;
  /**
  * Optional alert contact status filter (not_activated, paused, active, to_migrate).
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/all_alert_contacts#status DataUptimerobotAllAlertContacts#status}
  */
  readonly status?: string;
  /**
  * Optional alert contact type filter (email, pro_sms, mobile_app_ios, mobile_app_android, mobile_app_old, mobile_app, voice). The values `mobile_app_old` and `mobile_app` are deprecated; use `mobile_app_ios` and `mobile_app_android`.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/all_alert_contacts#type DataUptimerobotAllAlertContacts#type}
  */
  readonly type?: string;
  /**
  * Optional exact alert contact value filter. This may be an email address, phone number, or mobile device value and is stored as sensitive state.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/all_alert_contacts#value DataUptimerobotAllAlertContacts#value}
  */
  readonly value?: string;
}
export interface DataUptimerobotAllAlertContactsContacts {
}

export function dataUptimerobotAllAlertContactsContactsToTerraform(struct?: DataUptimerobotAllAlertContactsContacts): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
  }
}


export function dataUptimerobotAllAlertContactsContactsToHclTerraform(struct?: DataUptimerobotAllAlertContactsContacts): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
  };
  return attrs;
}

export class DataUptimerobotAllAlertContactsContactsOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  * @param complexObjectIndex the index of this item in the list
  * @param complexObjectIsFromSet whether the list is wrapping a set (will add tolist() to be able to access an item via an index)
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string, complexObjectIndex: number, complexObjectIsFromSet: boolean) {
    super(terraformResource, terraformAttribute, complexObjectIsFromSet, complexObjectIndex);
  }

  public get internalValue(): DataUptimerobotAllAlertContactsContacts | undefined {
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: DataUptimerobotAllAlertContactsContacts | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
    }
  }

  // id - computed: true, optional: false, required: false
  public get id() {
    return this.getStringAttribute('id');
  }

  // name - computed: true, optional: false, required: false
  public get name() {
    return this.getStringAttribute('name');
  }

  // notify_only - computed: true, optional: false, required: false
  public get notifyOnly() {
    return this.getBooleanAttribute('notify_only');
  }

  // org_alert_contact_id - computed: true, optional: false, required: false
  public get orgAlertContactId() {
    return this.getNumberAttribute('org_alert_contact_id');
  }

  // recurrence - computed: true, optional: false, required: false
  public get recurrence() {
    return this.getNumberAttribute('recurrence');
  }

  // status - computed: true, optional: false, required: false
  public get status() {
    return this.getStringAttribute('status');
  }

  // threshold - computed: true, optional: false, required: false
  public get threshold() {
    return this.getNumberAttribute('threshold');
  }

  // type - computed: true, optional: false, required: false
  public get type() {
    return this.getStringAttribute('type');
  }

  // user_id - computed: true, optional: false, required: false
  public get userId() {
    return this.getNumberAttribute('user_id');
  }

  // user_name - computed: true, optional: false, required: false
  public get userName() {
    return this.getStringAttribute('user_name');
  }

  // value - computed: true, optional: false, required: false
  public get value() {
    return this.getStringAttribute('value');
  }
}

export class DataUptimerobotAllAlertContactsContactsList extends cdktf.ComplexList {

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  * @param wrapsSet whether the list is wrapping a set (will add tolist() to be able to access an item via an index)
  */
  constructor(protected terraformResource: cdktf.IInterpolatingParent, protected terraformAttribute: string, protected wrapsSet: boolean) {
    super(terraformResource, terraformAttribute, wrapsSet)
  }

  /**
  * @param index the index of the item to return
  */
  public get(index: number): DataUptimerobotAllAlertContactsContactsOutputReference {
    return new DataUptimerobotAllAlertContactsContactsOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}

/**
* Represents a {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/all_alert_contacts uptimerobot_all_alert_contacts}
*/
export class DataUptimerobotAllAlertContacts extends cdktf.TerraformDataSource {

  // =================
  // STATIC PROPERTIES
  // =================
  public static readonly tfResourceType = "uptimerobot_all_alert_contacts";

  // ==============
  // STATIC Methods
  // ==============
  /**
  * Generates CDKTF code for importing a DataUptimerobotAllAlertContacts resource upon running "cdktf plan <stack-name>"
  * @param scope The scope in which to define this construct
  * @param importToId The construct id used in the generated config for the DataUptimerobotAllAlertContacts to import
  * @param importFromId The id of the existing DataUptimerobotAllAlertContacts that should be imported. Refer to the {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/all_alert_contacts#import import section} in the documentation of this resource for the id to use
  * @param provider? Optional instance of the provider where the DataUptimerobotAllAlertContacts to import is found
  */
  public static generateConfigForImport(scope: Construct, importToId: string, importFromId: string, provider?: cdktf.TerraformProvider) {
        return new cdktf.ImportableResource(scope, importToId, { terraformResourceType: "uptimerobot_all_alert_contacts", importId: importFromId, provider });
      }

  // ===========
  // INITIALIZER
  // ===========

  /**
  * Create a new {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/all_alert_contacts uptimerobot_all_alert_contacts} Data Source
  *
  * @param scope The scope in which to define this construct
  * @param id The scoped construct ID. Must be unique amongst siblings in the same scope
  * @param options DataUptimerobotAllAlertContactsConfig = {}
  */
  public constructor(scope: Construct, id: string, config: DataUptimerobotAllAlertContactsConfig = {}) {
    super(scope, id, {
      terraformResourceType: 'uptimerobot_all_alert_contacts',
      terraformGeneratorMetadata: {
        providerName: 'uptimerobot',
        providerVersion: '1.16.0'
      },
      provider: config.provider,
      dependsOn: config.dependsOn,
      count: config.count,
      lifecycle: config.lifecycle,
      provisioners: config.provisioners,
      connection: config.connection,
      forEach: config.forEach
    });
    this._name = config.name;
    this._notifyOnly = config.notifyOnly;
    this._status = config.status;
    this._type = config.type;
    this._value = config.value;
  }

  // ==========
  // ATTRIBUTES
  // ==========

  // contacts - computed: true, optional: false, required: false
  private _contacts = new DataUptimerobotAllAlertContactsContactsList(this, "contacts", false);
  public get contacts() {
    return this._contacts;
  }

  // ids - computed: true, optional: false, required: false
  public get ids() {
    return this.getListAttribute('ids');
  }

  // name - computed: false, optional: true, required: false
  private _name?: string; 
  public get name() {
    return this.getStringAttribute('name');
  }
  public set name(value: string) {
    this._name = value;
  }
  public resetName() {
    this._name = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get nameInput() {
    return this._name;
  }

  // notify_only - computed: false, optional: true, required: false
  private _notifyOnly?: boolean | cdktf.IResolvable; 
  public get notifyOnly() {
    return this.getBooleanAttribute('notify_only');
  }
  public set notifyOnly(value: boolean | cdktf.IResolvable) {
    this._notifyOnly = value;
  }
  public resetNotifyOnly() {
    this._notifyOnly = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get notifyOnlyInput() {
    return this._notifyOnly;
  }

  // status - computed: false, optional: true, required: false
  private _status?: string; 
  public get status() {
    return this.getStringAttribute('status');
  }
  public set status(value: string) {
    this._status = value;
  }
  public resetStatus() {
    this._status = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get statusInput() {
    return this._status;
  }

  // type - computed: false, optional: true, required: false
  private _type?: string; 
  public get type() {
    return this.getStringAttribute('type');
  }
  public set type(value: string) {
    this._type = value;
  }
  public resetType() {
    this._type = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get typeInput() {
    return this._type;
  }

  // value - computed: false, optional: true, required: false
  private _value?: string; 
  public get value() {
    return this.getStringAttribute('value');
  }
  public set value(value: string) {
    this._value = value;
  }
  public resetValue() {
    this._value = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get valueInput() {
    return this._value;
  }

  // =========
  // SYNTHESIS
  // =========

  protected synthesizeAttributes(): { [name: string]: any } {
    return {
      name: cdktf.stringToTerraform(this._name),
      notify_only: cdktf.booleanToTerraform(this._notifyOnly),
      status: cdktf.stringToTerraform(this._status),
      type: cdktf.stringToTerraform(this._type),
      value: cdktf.stringToTerraform(this._value),
    };
  }

  protected synthesizeHclAttributes(): { [name: string]: any } {
    const attrs = {
      name: {
        value: cdktf.stringToHclTerraform(this._name),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      notify_only: {
        value: cdktf.booleanToHclTerraform(this._notifyOnly),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      status: {
        value: cdktf.stringToHclTerraform(this._status),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      type: {
        value: cdktf.stringToHclTerraform(this._type),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      value: {
        value: cdktf.stringToHclTerraform(this._value),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
    };

    // remove undefined attributes
    return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined ))
  }
}
