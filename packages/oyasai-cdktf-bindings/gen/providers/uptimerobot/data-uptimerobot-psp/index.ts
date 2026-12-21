// https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/psp
// generated from terraform resource schema

import { Construct } from 'constructs';
import * as cdktf from 'cdktf';

// Configuration

export interface DataUptimerobotPspConfig extends cdktf.TerraformMetaArguments {
  /**
  * The PSP ID. Configure this for an exact lookup, or omit it and configure `name`.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/psp#id DataUptimerobotPsp#id}
  *
  * Please be aware that the id field is automatically added to all resources in Terraform providers using a Terraform provider SDK version below 2.
  * If you experience problems setting this value it might not be settable. Please take a look at the provider documentation to ensure it should be settable.
  */
  readonly id?: string;
  /**
  * The exact PSP name. PSP names are not guaranteed unique; if multiple PSPs match, configure `id` instead.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/psp#name DataUptimerobotPsp#name}
  */
  readonly name?: string;
}
export interface DataUptimerobotPspCustomSettingsColors {
}

export function dataUptimerobotPspCustomSettingsColorsToTerraform(struct?: DataUptimerobotPspCustomSettingsColors): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
  }
}


export function dataUptimerobotPspCustomSettingsColorsToHclTerraform(struct?: DataUptimerobotPspCustomSettingsColors): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
  };
  return attrs;
}

export class DataUptimerobotPspCustomSettingsColorsOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): DataUptimerobotPspCustomSettingsColors | undefined {
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: DataUptimerobotPspCustomSettingsColors | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
    }
  }

  // link - computed: true, optional: false, required: false
  public get link() {
    return this.getStringAttribute('link');
  }

  // main - computed: true, optional: false, required: false
  public get main() {
    return this.getStringAttribute('main');
  }

  // text - computed: true, optional: false, required: false
  public get text() {
    return this.getStringAttribute('text');
  }
}
export interface DataUptimerobotPspCustomSettingsFeatures {
}

export function dataUptimerobotPspCustomSettingsFeaturesToTerraform(struct?: DataUptimerobotPspCustomSettingsFeatures): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
  }
}


export function dataUptimerobotPspCustomSettingsFeaturesToHclTerraform(struct?: DataUptimerobotPspCustomSettingsFeatures): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
  };
  return attrs;
}

export class DataUptimerobotPspCustomSettingsFeaturesOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): DataUptimerobotPspCustomSettingsFeatures | undefined {
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: DataUptimerobotPspCustomSettingsFeatures | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
    }
  }

  // enable_details_page - computed: true, optional: false, required: false
  public get enableDetailsPage() {
    return this.getBooleanAttribute('enable_details_page');
  }

  // enable_floating_status - computed: true, optional: false, required: false
  public get enableFloatingStatus() {
    return this.getBooleanAttribute('enable_floating_status');
  }

  // hide_paused_monitors - computed: true, optional: false, required: false
  public get hidePausedMonitors() {
    return this.getBooleanAttribute('hide_paused_monitors');
  }

  // show_bars - computed: true, optional: false, required: false
  public get showBars() {
    return this.getBooleanAttribute('show_bars');
  }

  // show_monitor_url - computed: true, optional: false, required: false
  public get showMonitorUrl() {
    return this.getBooleanAttribute('show_monitor_url');
  }

  // show_outage_details - computed: true, optional: false, required: false
  public get showOutageDetails() {
    return this.getBooleanAttribute('show_outage_details');
  }

  // show_outage_updates - computed: true, optional: false, required: false
  public get showOutageUpdates() {
    return this.getBooleanAttribute('show_outage_updates');
  }

  // show_overall_uptime - computed: true, optional: false, required: false
  public get showOverallUptime() {
    return this.getBooleanAttribute('show_overall_uptime');
  }

  // show_uptime_percentage - computed: true, optional: false, required: false
  public get showUptimePercentage() {
    return this.getBooleanAttribute('show_uptime_percentage');
  }
}
export interface DataUptimerobotPspCustomSettingsFont {
}

export function dataUptimerobotPspCustomSettingsFontToTerraform(struct?: DataUptimerobotPspCustomSettingsFont): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
  }
}


export function dataUptimerobotPspCustomSettingsFontToHclTerraform(struct?: DataUptimerobotPspCustomSettingsFont): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
  };
  return attrs;
}

export class DataUptimerobotPspCustomSettingsFontOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): DataUptimerobotPspCustomSettingsFont | undefined {
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: DataUptimerobotPspCustomSettingsFont | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
    }
  }

  // family - computed: true, optional: false, required: false
  public get family() {
    return this.getStringAttribute('family');
  }
}
export interface DataUptimerobotPspCustomSettingsPage {
}

export function dataUptimerobotPspCustomSettingsPageToTerraform(struct?: DataUptimerobotPspCustomSettingsPage): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
  }
}


export function dataUptimerobotPspCustomSettingsPageToHclTerraform(struct?: DataUptimerobotPspCustomSettingsPage): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
  };
  return attrs;
}

export class DataUptimerobotPspCustomSettingsPageOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): DataUptimerobotPspCustomSettingsPage | undefined {
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: DataUptimerobotPspCustomSettingsPage | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
    }
  }

  // density - computed: true, optional: false, required: false
  public get density() {
    return this.getStringAttribute('density');
  }

  // layout - computed: true, optional: false, required: false
  public get layout() {
    return this.getStringAttribute('layout');
  }

  // show_monitor_groups - computed: true, optional: false, required: false
  public get showMonitorGroups() {
    return this.getBooleanAttribute('show_monitor_groups');
  }

  // theme - computed: true, optional: false, required: false
  public get theme() {
    return this.getStringAttribute('theme');
  }
}
export interface DataUptimerobotPspCustomSettings {
}

export function dataUptimerobotPspCustomSettingsToTerraform(struct?: DataUptimerobotPspCustomSettings): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
  }
}


export function dataUptimerobotPspCustomSettingsToHclTerraform(struct?: DataUptimerobotPspCustomSettings): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
  };
  return attrs;
}

export class DataUptimerobotPspCustomSettingsOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): DataUptimerobotPspCustomSettings | undefined {
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: DataUptimerobotPspCustomSettings | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
    }
  }

  // colors - computed: true, optional: false, required: false
  private _colors = new DataUptimerobotPspCustomSettingsColorsOutputReference(this, "colors");
  public get colors() {
    return this._colors;
  }

  // features - computed: true, optional: false, required: false
  private _features = new DataUptimerobotPspCustomSettingsFeaturesOutputReference(this, "features");
  public get features() {
    return this._features;
  }

  // font - computed: true, optional: false, required: false
  private _font = new DataUptimerobotPspCustomSettingsFontOutputReference(this, "font");
  public get font() {
    return this._font;
  }

  // page - computed: true, optional: false, required: false
  private _page = new DataUptimerobotPspCustomSettingsPageOutputReference(this, "page");
  public get page() {
    return this._page;
  }
}

/**
* Represents a {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/psp uptimerobot_psp}
*/
export class DataUptimerobotPsp extends cdktf.TerraformDataSource {

  // =================
  // STATIC PROPERTIES
  // =================
  public static readonly tfResourceType = "uptimerobot_psp";

  // ==============
  // STATIC Methods
  // ==============
  /**
  * Generates CDKTF code for importing a DataUptimerobotPsp resource upon running "cdktf plan <stack-name>"
  * @param scope The scope in which to define this construct
  * @param importToId The construct id used in the generated config for the DataUptimerobotPsp to import
  * @param importFromId The id of the existing DataUptimerobotPsp that should be imported. Refer to the {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/psp#import import section} in the documentation of this resource for the id to use
  * @param provider? Optional instance of the provider where the DataUptimerobotPsp to import is found
  */
  public static generateConfigForImport(scope: Construct, importToId: string, importFromId: string, provider?: cdktf.TerraformProvider) {
        return new cdktf.ImportableResource(scope, importToId, { terraformResourceType: "uptimerobot_psp", importId: importFromId, provider });
      }

  // ===========
  // INITIALIZER
  // ===========

  /**
  * Create a new {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/psp uptimerobot_psp} Data Source
  *
  * @param scope The scope in which to define this construct
  * @param id The scoped construct ID. Must be unique amongst siblings in the same scope
  * @param options DataUptimerobotPspConfig = {}
  */
  public constructor(scope: Construct, id: string, config: DataUptimerobotPspConfig = {}) {
    super(scope, id, {
      terraformResourceType: 'uptimerobot_psp',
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
    this._id = config.id;
    this._name = config.name;
  }

  // ==========
  // ATTRIBUTES
  // ==========

  // auto_add_monitors - computed: true, optional: false, required: false
  public get autoAddMonitors() {
    return this.getBooleanAttribute('auto_add_monitors');
  }

  // custom_domain - computed: true, optional: false, required: false
  public get customDomain() {
    return this.getStringAttribute('custom_domain');
  }

  // custom_settings - computed: true, optional: false, required: false
  private _customSettings = new DataUptimerobotPspCustomSettingsOutputReference(this, "custom_settings");
  public get customSettings() {
    return this._customSettings;
  }

  // ga_code - computed: true, optional: false, required: false
  public get gaCode() {
    return this.getStringAttribute('ga_code');
  }

  // hide_url_links - computed: true, optional: false, required: false
  public get hideUrlLinks() {
    return this.getBooleanAttribute('hide_url_links');
  }

  // homepage_link - computed: true, optional: false, required: false
  public get homepageLink() {
    return this.getStringAttribute('homepage_link');
  }

  // id - computed: true, optional: true, required: false
  private _id?: string; 
  public get id() {
    return this.getStringAttribute('id');
  }
  public set id(value: string) {
    this._id = value;
  }
  public resetId() {
    this._id = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get idInput() {
    return this._id;
  }

  // is_password_set - computed: true, optional: false, required: false
  public get isPasswordSet() {
    return this.getBooleanAttribute('is_password_set');
  }

  // monitor_ids - computed: true, optional: false, required: false
  public get monitorIds() {
    return cdktf.Token.asNumberList(cdktf.Fn.tolist(this.getNumberListAttribute('monitor_ids')));
  }

  // monitor_sort - computed: true, optional: false, required: false
  public get monitorSort() {
    return this.getStringAttribute('monitor_sort');
  }

  // monitors_count - computed: true, optional: false, required: false
  public get monitorsCount() {
    return this.getNumberAttribute('monitors_count');
  }

  // name - computed: true, optional: true, required: false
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

  // no_index - computed: true, optional: false, required: false
  public get noIndex() {
    return this.getBooleanAttribute('no_index');
  }

  // pinned_announcement_id - computed: true, optional: false, required: false
  public get pinnedAnnouncementId() {
    return this.getNumberAttribute('pinned_announcement_id');
  }

  // share_analytics_consent - computed: true, optional: false, required: false
  public get shareAnalyticsConsent() {
    return this.getBooleanAttribute('share_analytics_consent');
  }

  // show_cookie_bar - computed: true, optional: false, required: false
  public get showCookieBar() {
    return this.getBooleanAttribute('show_cookie_bar');
  }

  // status - computed: true, optional: false, required: false
  public get status() {
    return this.getStringAttribute('status');
  }

  // subscription - computed: true, optional: false, required: false
  public get subscription() {
    return this.getBooleanAttribute('subscription');
  }

  // tag_ids - computed: true, optional: false, required: false
  public get tagIds() {
    return cdktf.Token.asNumberList(cdktf.Fn.tolist(this.getNumberListAttribute('tag_ids')));
  }

  // url_key - computed: true, optional: false, required: false
  public get urlKey() {
    return this.getStringAttribute('url_key');
  }

  // use_small_cookie_consent_modal - computed: true, optional: false, required: false
  public get useSmallCookieConsentModal() {
    return this.getBooleanAttribute('use_small_cookie_consent_modal');
  }

  // =========
  // SYNTHESIS
  // =========

  protected synthesizeAttributes(): { [name: string]: any } {
    return {
      id: cdktf.stringToTerraform(this._id),
      name: cdktf.stringToTerraform(this._name),
    };
  }

  protected synthesizeHclAttributes(): { [name: string]: any } {
    const attrs = {
      id: {
        value: cdktf.stringToHclTerraform(this._id),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      name: {
        value: cdktf.stringToHclTerraform(this._name),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
    };

    // remove undefined attributes
    return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined ))
  }
}
