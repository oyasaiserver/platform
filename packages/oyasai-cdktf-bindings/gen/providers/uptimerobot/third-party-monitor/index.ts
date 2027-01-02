// https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/third_party_monitor
// generated from terraform resource schema

import { Construct } from 'constructs';
import * as cdktf from 'cdktf';

// Configuration

export interface ThirdPartyMonitorConfig extends cdktf.TerraformMetaArguments {
  /**
  * Alert contacts or integrations. Omission inherits the account default on creation and preserves assignments on update. Use `[]` to remove every assignment.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/third_party_monitor#assigned_alert_contacts ThirdPartyMonitor#assigned_alert_contacts}
  */
  readonly assignedAlertContacts?: ThirdPartyMonitorAssignedAlertContacts[] | cdktf.IResolvable;
  /**
  * Component IDs from `uptimerobot_third_party_service`. Use `[]` for the whole service. Omission tracks the whole service on creation and preserves the existing selection on updates.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/third_party_monitor#component_ids ThirdPartyMonitor#component_ids}
  */
  readonly componentIds?: number[];
  /**
  * Monitor group ID. Use `0` for the default group. Omission uses the default group on creation and preserves the existing group on update.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/third_party_monitor#group_id ThirdPartyMonitor#group_id}
  */
  readonly groupId?: number;
  /**
  * Notify on scheduled maintenance and updates. Defaults to enabled on creation. Omit to keep the current setting. Explicit changes on creation require a follow-up update.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/third_party_monitor#maintenance_notifications_enabled ThirdPartyMonitor#maintenance_notifications_enabled}
  */
  readonly maintenanceNotificationsEnabled?: boolean | cdktf.IResolvable;
  /**
  * Incident notification settings. Omission uses the service defaults on creation and preserves current settings on updates.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/third_party_monitor#notify ThirdPartyMonitor#notify}
  */
  readonly notify?: ThirdPartyMonitorNotify;
  /**
  * Numeric catalog ID from `uptimerobot_third_party_services`. Changing the provider replaces this monitor.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/third_party_monitor#provider_id ThirdPartyMonitor#provider_id}
  */
  readonly providerId: number;
}
export interface ThirdPartyMonitorAssignedAlertContacts {
  /**
  * Numeric ID of an alert contact or integration. Each ID can appear once.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/third_party_monitor#alert_contact_id ThirdPartyMonitor#alert_contact_id}
  */
  readonly alertContactId: string;
  /**
  * Minutes between repeated alerts. Zero disables repeats.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/third_party_monitor#recurrence ThirdPartyMonitor#recurrence}
  */
  readonly recurrence: number;
  /**
  * Minutes before the first alert. Zero sends it immediately.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/third_party_monitor#threshold ThirdPartyMonitor#threshold}
  */
  readonly threshold: number;
}

export function thirdPartyMonitorAssignedAlertContactsToTerraform(struct?: ThirdPartyMonitorAssignedAlertContacts | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    alert_contact_id: cdktf.stringToTerraform(struct!.alertContactId),
    recurrence: cdktf.numberToTerraform(struct!.recurrence),
    threshold: cdktf.numberToTerraform(struct!.threshold),
  }
}


export function thirdPartyMonitorAssignedAlertContactsToHclTerraform(struct?: ThirdPartyMonitorAssignedAlertContacts | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    alert_contact_id: {
      value: cdktf.stringToHclTerraform(struct!.alertContactId),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    recurrence: {
      value: cdktf.numberToHclTerraform(struct!.recurrence),
      isBlock: false,
      type: "simple",
      storageClassType: "number",
    },
    threshold: {
      value: cdktf.numberToHclTerraform(struct!.threshold),
      isBlock: false,
      type: "simple",
      storageClassType: "number",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class ThirdPartyMonitorAssignedAlertContactsOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  * @param complexObjectIndex the index of this item in the list
  * @param complexObjectIsFromSet whether the list is wrapping a set (will add tolist() to be able to access an item via an index)
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string, complexObjectIndex: number, complexObjectIsFromSet: boolean) {
    super(terraformResource, terraformAttribute, complexObjectIsFromSet, complexObjectIndex);
  }

  public get internalValue(): ThirdPartyMonitorAssignedAlertContacts | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._alertContactId !== undefined) {
      hasAnyValues = true;
      internalValueResult.alertContactId = this._alertContactId;
    }
    if (this._recurrence !== undefined) {
      hasAnyValues = true;
      internalValueResult.recurrence = this._recurrence;
    }
    if (this._threshold !== undefined) {
      hasAnyValues = true;
      internalValueResult.threshold = this._threshold;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: ThirdPartyMonitorAssignedAlertContacts | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._alertContactId = undefined;
      this._recurrence = undefined;
      this._threshold = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._alertContactId = value.alertContactId;
      this._recurrence = value.recurrence;
      this._threshold = value.threshold;
    }
  }

  // alert_contact_id - computed: true, optional: false, required: true
  private _alertContactId?: string; 
  public get alertContactId() {
    return this.getStringAttribute('alert_contact_id');
  }
  public set alertContactId(value: string) {
    this._alertContactId = value;
  }
  // Temporarily expose input value. Use with caution.
  public get alertContactIdInput() {
    return this._alertContactId;
  }

  // recurrence - computed: true, optional: false, required: true
  private _recurrence?: number; 
  public get recurrence() {
    return this.getNumberAttribute('recurrence');
  }
  public set recurrence(value: number) {
    this._recurrence = value;
  }
  // Temporarily expose input value. Use with caution.
  public get recurrenceInput() {
    return this._recurrence;
  }

  // threshold - computed: true, optional: false, required: true
  private _threshold?: number; 
  public get threshold() {
    return this.getNumberAttribute('threshold');
  }
  public set threshold(value: number) {
    this._threshold = value;
  }
  // Temporarily expose input value. Use with caution.
  public get thresholdInput() {
    return this._threshold;
  }
}

export class ThirdPartyMonitorAssignedAlertContactsList extends cdktf.ComplexList {
  public internalValue? : ThirdPartyMonitorAssignedAlertContacts[] | cdktf.IResolvable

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
  public get(index: number): ThirdPartyMonitorAssignedAlertContactsOutputReference {
    return new ThirdPartyMonitorAssignedAlertContactsOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface ThirdPartyMonitorNotify {
  /**
  * Send follow-up notifications for incident updates.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/third_party_monitor#incremental_updates ThirdPartyMonitor#incremental_updates}
  */
  readonly incrementalUpdates: boolean | cdktf.IResolvable;
  /**
  * Incidents to notify about. Use `all`, `major` or `none`.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/third_party_monitor#severity ThirdPartyMonitor#severity}
  */
  readonly severity: string;
}

export function thirdPartyMonitorNotifyToTerraform(struct?: ThirdPartyMonitorNotify | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    incremental_updates: cdktf.booleanToTerraform(struct!.incrementalUpdates),
    severity: cdktf.stringToTerraform(struct!.severity),
  }
}


export function thirdPartyMonitorNotifyToHclTerraform(struct?: ThirdPartyMonitorNotify | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    incremental_updates: {
      value: cdktf.booleanToHclTerraform(struct!.incrementalUpdates),
      isBlock: false,
      type: "simple",
      storageClassType: "boolean",
    },
    severity: {
      value: cdktf.stringToHclTerraform(struct!.severity),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class ThirdPartyMonitorNotifyOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): ThirdPartyMonitorNotify | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._incrementalUpdates !== undefined) {
      hasAnyValues = true;
      internalValueResult.incrementalUpdates = this._incrementalUpdates;
    }
    if (this._severity !== undefined) {
      hasAnyValues = true;
      internalValueResult.severity = this._severity;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: ThirdPartyMonitorNotify | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._incrementalUpdates = undefined;
      this._severity = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._incrementalUpdates = value.incrementalUpdates;
      this._severity = value.severity;
    }
  }

  // incremental_updates - computed: true, optional: false, required: true
  private _incrementalUpdates?: boolean | cdktf.IResolvable; 
  public get incrementalUpdates() {
    return this.getBooleanAttribute('incremental_updates');
  }
  public set incrementalUpdates(value: boolean | cdktf.IResolvable) {
    this._incrementalUpdates = value;
  }
  // Temporarily expose input value. Use with caution.
  public get incrementalUpdatesInput() {
    return this._incrementalUpdates;
  }

  // severity - computed: true, optional: false, required: true
  private _severity?: string; 
  public get severity() {
    return this.getStringAttribute('severity');
  }
  public set severity(value: string) {
    this._severity = value;
  }
  // Temporarily expose input value. Use with caution.
  public get severityInput() {
    return this._severity;
  }
}

/**
* Represents a {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/third_party_monitor uptimerobot_third_party_monitor}
*/
export class ThirdPartyMonitor extends cdktf.TerraformResource {

  // =================
  // STATIC PROPERTIES
  // =================
  public static readonly tfResourceType = "uptimerobot_third_party_monitor";

  // ==============
  // STATIC Methods
  // ==============
  /**
  * Generates CDKTF code for importing a ThirdPartyMonitor resource upon running "cdktf plan <stack-name>"
  * @param scope The scope in which to define this construct
  * @param importToId The construct id used in the generated config for the ThirdPartyMonitor to import
  * @param importFromId The id of the existing ThirdPartyMonitor that should be imported. Refer to the {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/third_party_monitor#import import section} in the documentation of this resource for the id to use
  * @param provider? Optional instance of the provider where the ThirdPartyMonitor to import is found
  */
  public static generateConfigForImport(scope: Construct, importToId: string, importFromId: string, provider?: cdktf.TerraformProvider) {
        return new cdktf.ImportableResource(scope, importToId, { terraformResourceType: "uptimerobot_third_party_monitor", importId: importFromId, provider });
      }

  // ===========
  // INITIALIZER
  // ===========

  /**
  * Create a new {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/third_party_monitor uptimerobot_third_party_monitor} Resource
  *
  * @param scope The scope in which to define this construct
  * @param id The scoped construct ID. Must be unique amongst siblings in the same scope
  * @param options ThirdPartyMonitorConfig
  */
  public constructor(scope: Construct, id: string, config: ThirdPartyMonitorConfig) {
    super(scope, id, {
      terraformResourceType: 'uptimerobot_third_party_monitor',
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
    this._assignedAlertContacts.internalValue = config.assignedAlertContacts;
    this._componentIds = config.componentIds;
    this._groupId = config.groupId;
    this._maintenanceNotificationsEnabled = config.maintenanceNotificationsEnabled;
    this._notify.internalValue = config.notify;
    this._providerId = config.providerId;
  }

  // ==========
  // ATTRIBUTES
  // ==========

  // assigned_alert_contacts - computed: true, optional: true, required: false
  private _assignedAlertContacts = new ThirdPartyMonitorAssignedAlertContactsList(this, "assigned_alert_contacts", true);
  public get assignedAlertContacts() {
    return this._assignedAlertContacts;
  }
  public putAssignedAlertContacts(value: ThirdPartyMonitorAssignedAlertContacts[] | cdktf.IResolvable) {
    this._assignedAlertContacts.internalValue = value;
  }
  public resetAssignedAlertContacts() {
    this._assignedAlertContacts.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get assignedAlertContactsInput() {
    return this._assignedAlertContacts.internalValue;
  }

  // component_ids - computed: true, optional: true, required: false
  private _componentIds?: number[]; 
  public get componentIds() {
    return cdktf.Token.asNumberList(cdktf.Fn.tolist(this.getNumberListAttribute('component_ids')));
  }
  public set componentIds(value: number[]) {
    this._componentIds = value;
  }
  public resetComponentIds() {
    this._componentIds = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get componentIdsInput() {
    return this._componentIds;
  }

  // current_state - computed: true, optional: false, required: false
  public get currentState() {
    return this.getStringAttribute('current_state');
  }

  // group_id - computed: true, optional: true, required: false
  private _groupId?: number; 
  public get groupId() {
    return this.getNumberAttribute('group_id');
  }
  public set groupId(value: number) {
    this._groupId = value;
  }
  public resetGroupId() {
    this._groupId = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get groupIdInput() {
    return this._groupId;
  }

  // id - computed: true, optional: false, required: false
  public get id() {
    return this.getStringAttribute('id');
  }

  // maintenance_notifications_enabled - computed: true, optional: true, required: false
  private _maintenanceNotificationsEnabled?: boolean | cdktf.IResolvable; 
  public get maintenanceNotificationsEnabled() {
    return this.getBooleanAttribute('maintenance_notifications_enabled');
  }
  public set maintenanceNotificationsEnabled(value: boolean | cdktf.IResolvable) {
    this._maintenanceNotificationsEnabled = value;
  }
  public resetMaintenanceNotificationsEnabled() {
    this._maintenanceNotificationsEnabled = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get maintenanceNotificationsEnabledInput() {
    return this._maintenanceNotificationsEnabled;
  }

  // name - computed: true, optional: false, required: false
  public get name() {
    return this.getStringAttribute('name');
  }

  // needs_review - computed: true, optional: false, required: false
  public get needsReview() {
    return this.getBooleanAttribute('needs_review');
  }

  // notify - computed: true, optional: true, required: false
  private _notify = new ThirdPartyMonitorNotifyOutputReference(this, "notify");
  public get notify() {
    return this._notify;
  }
  public putNotify(value: ThirdPartyMonitorNotify) {
    this._notify.internalValue = value;
  }
  public resetNotify() {
    this._notify.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get notifyInput() {
    return this._notify.internalValue;
  }

  // provider_id - computed: false, optional: false, required: true
  private _providerId?: number; 
  public get providerId() {
    return this.getNumberAttribute('provider_id');
  }
  public set providerId(value: number) {
    this._providerId = value;
  }
  // Temporarily expose input value. Use with caution.
  public get providerIdInput() {
    return this._providerId;
  }

  // status_page_url - computed: true, optional: false, required: false
  public get statusPageUrl() {
    return this.getStringAttribute('status_page_url');
  }

  // =========
  // SYNTHESIS
  // =========

  protected synthesizeAttributes(): { [name: string]: any } {
    return {
      assigned_alert_contacts: cdktf.listMapper(thirdPartyMonitorAssignedAlertContactsToTerraform, false)(this._assignedAlertContacts.internalValue),
      component_ids: cdktf.listMapper(cdktf.numberToTerraform, false)(this._componentIds),
      group_id: cdktf.numberToTerraform(this._groupId),
      maintenance_notifications_enabled: cdktf.booleanToTerraform(this._maintenanceNotificationsEnabled),
      notify: thirdPartyMonitorNotifyToTerraform(this._notify.internalValue),
      provider_id: cdktf.numberToTerraform(this._providerId),
    };
  }

  protected synthesizeHclAttributes(): { [name: string]: any } {
    const attrs = {
      assigned_alert_contacts: {
        value: cdktf.listMapperHcl(thirdPartyMonitorAssignedAlertContactsToHclTerraform, false)(this._assignedAlertContacts.internalValue),
        isBlock: true,
        type: "set",
        storageClassType: "ThirdPartyMonitorAssignedAlertContactsList",
      },
      component_ids: {
        value: cdktf.listMapperHcl(cdktf.numberToHclTerraform, false)(this._componentIds),
        isBlock: false,
        type: "set",
        storageClassType: "numberList",
      },
      group_id: {
        value: cdktf.numberToHclTerraform(this._groupId),
        isBlock: false,
        type: "simple",
        storageClassType: "number",
      },
      maintenance_notifications_enabled: {
        value: cdktf.booleanToHclTerraform(this._maintenanceNotificationsEnabled),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      notify: {
        value: thirdPartyMonitorNotifyToHclTerraform(this._notify.internalValue),
        isBlock: true,
        type: "struct",
        storageClassType: "ThirdPartyMonitorNotify",
      },
      provider_id: {
        value: cdktf.numberToHclTerraform(this._providerId),
        isBlock: false,
        type: "simple",
        storageClassType: "number",
      },
    };

    // remove undefined attributes
    return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined ))
  }
}
