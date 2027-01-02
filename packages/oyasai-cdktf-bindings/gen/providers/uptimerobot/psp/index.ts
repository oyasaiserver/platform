// https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp
// generated from terraform resource schema

import { Construct } from 'constructs';
import * as cdktf from 'cdktf';

// Configuration

export interface PspConfig extends cdktf.TerraformMetaArguments {
  /**
  * Whether the PSP automatically includes all current and future monitors. When set to `true`, the provider sends the UptimeRobot API auto-add sentinel and `monitor_ids` must not contain explicit monitor IDs.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#auto_add_monitors Psp#auto_add_monitors}
  */
  readonly autoAddMonitors?: boolean | cdktf.IResolvable;
  /**
  * Custom domain for the PSP
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#custom_domain Psp#custom_domain}
  */
  readonly customDomain?: string;
  /**
  * Custom settings for the PSP
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#custom_settings Psp#custom_settings}
  */
  readonly customSettings?: PspCustomSettings;
  /**
  * Google Analytics code
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#ga_code Psp#ga_code}
  */
  readonly gaCode?: string;
  /**
  * Whether to hide URL links
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#hide_url_links Psp#hide_url_links}
  */
  readonly hideUrlLinks?: boolean | cdktf.IResolvable;
  /**
  * Homepage link for the PSP
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#homepage_link Psp#homepage_link}
  */
  readonly homepageLink?: string;
  /**
  * Local filesystem path to icon image file to upload via multipart/form-data.
  * 
  * This field accepts only local filesystem paths. If you need a remote file, download it first (for example in CI) and then pass the downloaded file path.
  * 
  * Set to an empty string (`""`) to clear the existing icon.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#icon Psp#icon}
  */
  readonly icon?: string;
  /**
  * Local filesystem path to logo image file to upload via multipart/form-data.
  * 
  * This field accepts only local filesystem paths. If you need a remote file, download it first (for example in CI) and then pass the downloaded file path.
  * 
  * Set to an empty string (`""`) to clear the existing logo.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#logo Psp#logo}
  */
  readonly logo?: string;
  /**
  * Set of monitor IDs assigned to the PSP. Use `auto_add_monitors = true` to automatically include all current and future monitors. `monitor_ids = [0]` remains supported as the UptimeRobot API auto-add sentinel for backward compatibility.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#monitor_ids Psp#monitor_ids}
  */
  readonly monitorIds?: number[];
  /**
  * Sort order for monitors displayed on the PSP. Supported values are `friendly_name_asc`, `friendly_name_desc`, `status_up_down_paused`, and `status_down_up_paused`.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#monitor_sort Psp#monitor_sort}
  */
  readonly monitorSort?: string;
  /**
  * Name of the PSP
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#name Psp#name}
  */
  readonly name: string;
  /**
  * Whether to prevent indexing
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#no_index Psp#no_index}
  */
  readonly noIndex?: boolean | cdktf.IResolvable;
  /**
  * Password for accessing the PSP page.
  * - Redacted in CLI output and logs.
  * - Not returned by the UptimeRobot API. 'is_password_set' attribute tells that password was set for psp or not.
  * - The provider keeps the last configured value in state.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#password Psp#password}
  */
  readonly password?: string;
  /**
  * ID of pinned announcement
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#pinned_announcement_id Psp#pinned_announcement_id}
  */
  readonly pinnedAnnouncementId?: number;
  /**
  * Whether analytics sharing is consented
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#share_analytics_consent Psp#share_analytics_consent}
  */
  readonly shareAnalyticsConsent?: boolean | cdktf.IResolvable;
  /**
  * Whether to show cookie bar
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#show_cookie_bar Psp#show_cookie_bar}
  */
  readonly showCookieBar?: boolean | cdktf.IResolvable;
  /**
  * Status of the PSP
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#status Psp#status}
  */
  readonly status?: string;
  /**
  * Whether subscription is enabled
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#subscription Psp#subscription}
  */
  readonly subscription?: boolean | cdktf.IResolvable;
  /**
  * Set of monitor tag IDs. PSP monitors are resolved server-side from the configured tags and are additive with monitor_ids.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#tag_ids Psp#tag_ids}
  */
  readonly tagIds?: number[];
  /**
  * Whether to use small cookie consent modal
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#use_small_cookie_consent_modal Psp#use_small_cookie_consent_modal}
  */
  readonly useSmallCookieConsentModal?: boolean | cdktf.IResolvable;
}
export interface PspCustomSettingsColors {
  /**
  * Link color
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#link Psp#link}
  */
  readonly link?: string;
  /**
  * Main color
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#main Psp#main}
  */
  readonly main?: string;
  /**
  * Text color
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#text Psp#text}
  */
  readonly text?: string;
}

export function pspCustomSettingsColorsToTerraform(struct?: PspCustomSettingsColors | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    link: cdktf.stringToTerraform(struct!.link),
    main: cdktf.stringToTerraform(struct!.main),
    text: cdktf.stringToTerraform(struct!.text),
  }
}


export function pspCustomSettingsColorsToHclTerraform(struct?: PspCustomSettingsColors | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    link: {
      value: cdktf.stringToHclTerraform(struct!.link),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    main: {
      value: cdktf.stringToHclTerraform(struct!.main),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    text: {
      value: cdktf.stringToHclTerraform(struct!.text),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class PspCustomSettingsColorsOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): PspCustomSettingsColors | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._link !== undefined) {
      hasAnyValues = true;
      internalValueResult.link = this._link;
    }
    if (this._main !== undefined) {
      hasAnyValues = true;
      internalValueResult.main = this._main;
    }
    if (this._text !== undefined) {
      hasAnyValues = true;
      internalValueResult.text = this._text;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: PspCustomSettingsColors | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._link = undefined;
      this._main = undefined;
      this._text = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._link = value.link;
      this._main = value.main;
      this._text = value.text;
    }
  }

  // link - computed: true, optional: true, required: false
  private _link?: string; 
  public get link() {
    return this.getStringAttribute('link');
  }
  public set link(value: string) {
    this._link = value;
  }
  public resetLink() {
    this._link = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get linkInput() {
    return this._link;
  }

  // main - computed: true, optional: true, required: false
  private _main?: string; 
  public get main() {
    return this.getStringAttribute('main');
  }
  public set main(value: string) {
    this._main = value;
  }
  public resetMain() {
    this._main = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get mainInput() {
    return this._main;
  }

  // text - computed: true, optional: true, required: false
  private _text?: string; 
  public get text() {
    return this.getStringAttribute('text');
  }
  public set text(value: string) {
    this._text = value;
  }
  public resetText() {
    this._text = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get textInput() {
    return this._text;
  }
}
export interface PspCustomSettingsFeatures {
  /**
  * Whether to enable details page
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#enable_details_page Psp#enable_details_page}
  */
  readonly enableDetailsPage?: boolean | cdktf.IResolvable;
  /**
  * Whether to enable floating status
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#enable_floating_status Psp#enable_floating_status}
  */
  readonly enableFloatingStatus?: boolean | cdktf.IResolvable;
  /**
  * Whether to hide paused monitors
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#hide_paused_monitors Psp#hide_paused_monitors}
  */
  readonly hidePausedMonitors?: boolean | cdktf.IResolvable;
  /**
  * Whether to show bars
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#show_bars Psp#show_bars}
  */
  readonly showBars?: boolean | cdktf.IResolvable;
  /**
  * Whether to show monitor URL
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#show_monitor_url Psp#show_monitor_url}
  */
  readonly showMonitorUrl?: boolean | cdktf.IResolvable;
  /**
  * Whether to show outage details
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#show_outage_details Psp#show_outage_details}
  */
  readonly showOutageDetails?: boolean | cdktf.IResolvable;
  /**
  * Whether to show outage updates
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#show_outage_updates Psp#show_outage_updates}
  */
  readonly showOutageUpdates?: boolean | cdktf.IResolvable;
  /**
  * Whether to show overall uptime
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#show_overall_uptime Psp#show_overall_uptime}
  */
  readonly showOverallUptime?: boolean | cdktf.IResolvable;
  /**
  * Whether to show uptime percentage
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#show_uptime_percentage Psp#show_uptime_percentage}
  */
  readonly showUptimePercentage?: boolean | cdktf.IResolvable;
}

export function pspCustomSettingsFeaturesToTerraform(struct?: PspCustomSettingsFeatures | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    enable_details_page: cdktf.booleanToTerraform(struct!.enableDetailsPage),
    enable_floating_status: cdktf.booleanToTerraform(struct!.enableFloatingStatus),
    hide_paused_monitors: cdktf.booleanToTerraform(struct!.hidePausedMonitors),
    show_bars: cdktf.booleanToTerraform(struct!.showBars),
    show_monitor_url: cdktf.booleanToTerraform(struct!.showMonitorUrl),
    show_outage_details: cdktf.booleanToTerraform(struct!.showOutageDetails),
    show_outage_updates: cdktf.booleanToTerraform(struct!.showOutageUpdates),
    show_overall_uptime: cdktf.booleanToTerraform(struct!.showOverallUptime),
    show_uptime_percentage: cdktf.booleanToTerraform(struct!.showUptimePercentage),
  }
}


export function pspCustomSettingsFeaturesToHclTerraform(struct?: PspCustomSettingsFeatures | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    enable_details_page: {
      value: cdktf.booleanToHclTerraform(struct!.enableDetailsPage),
      isBlock: false,
      type: "simple",
      storageClassType: "boolean",
    },
    enable_floating_status: {
      value: cdktf.booleanToHclTerraform(struct!.enableFloatingStatus),
      isBlock: false,
      type: "simple",
      storageClassType: "boolean",
    },
    hide_paused_monitors: {
      value: cdktf.booleanToHclTerraform(struct!.hidePausedMonitors),
      isBlock: false,
      type: "simple",
      storageClassType: "boolean",
    },
    show_bars: {
      value: cdktf.booleanToHclTerraform(struct!.showBars),
      isBlock: false,
      type: "simple",
      storageClassType: "boolean",
    },
    show_monitor_url: {
      value: cdktf.booleanToHclTerraform(struct!.showMonitorUrl),
      isBlock: false,
      type: "simple",
      storageClassType: "boolean",
    },
    show_outage_details: {
      value: cdktf.booleanToHclTerraform(struct!.showOutageDetails),
      isBlock: false,
      type: "simple",
      storageClassType: "boolean",
    },
    show_outage_updates: {
      value: cdktf.booleanToHclTerraform(struct!.showOutageUpdates),
      isBlock: false,
      type: "simple",
      storageClassType: "boolean",
    },
    show_overall_uptime: {
      value: cdktf.booleanToHclTerraform(struct!.showOverallUptime),
      isBlock: false,
      type: "simple",
      storageClassType: "boolean",
    },
    show_uptime_percentage: {
      value: cdktf.booleanToHclTerraform(struct!.showUptimePercentage),
      isBlock: false,
      type: "simple",
      storageClassType: "boolean",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class PspCustomSettingsFeaturesOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): PspCustomSettingsFeatures | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._enableDetailsPage !== undefined) {
      hasAnyValues = true;
      internalValueResult.enableDetailsPage = this._enableDetailsPage;
    }
    if (this._enableFloatingStatus !== undefined) {
      hasAnyValues = true;
      internalValueResult.enableFloatingStatus = this._enableFloatingStatus;
    }
    if (this._hidePausedMonitors !== undefined) {
      hasAnyValues = true;
      internalValueResult.hidePausedMonitors = this._hidePausedMonitors;
    }
    if (this._showBars !== undefined) {
      hasAnyValues = true;
      internalValueResult.showBars = this._showBars;
    }
    if (this._showMonitorUrl !== undefined) {
      hasAnyValues = true;
      internalValueResult.showMonitorUrl = this._showMonitorUrl;
    }
    if (this._showOutageDetails !== undefined) {
      hasAnyValues = true;
      internalValueResult.showOutageDetails = this._showOutageDetails;
    }
    if (this._showOutageUpdates !== undefined) {
      hasAnyValues = true;
      internalValueResult.showOutageUpdates = this._showOutageUpdates;
    }
    if (this._showOverallUptime !== undefined) {
      hasAnyValues = true;
      internalValueResult.showOverallUptime = this._showOverallUptime;
    }
    if (this._showUptimePercentage !== undefined) {
      hasAnyValues = true;
      internalValueResult.showUptimePercentage = this._showUptimePercentage;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: PspCustomSettingsFeatures | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._enableDetailsPage = undefined;
      this._enableFloatingStatus = undefined;
      this._hidePausedMonitors = undefined;
      this._showBars = undefined;
      this._showMonitorUrl = undefined;
      this._showOutageDetails = undefined;
      this._showOutageUpdates = undefined;
      this._showOverallUptime = undefined;
      this._showUptimePercentage = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._enableDetailsPage = value.enableDetailsPage;
      this._enableFloatingStatus = value.enableFloatingStatus;
      this._hidePausedMonitors = value.hidePausedMonitors;
      this._showBars = value.showBars;
      this._showMonitorUrl = value.showMonitorUrl;
      this._showOutageDetails = value.showOutageDetails;
      this._showOutageUpdates = value.showOutageUpdates;
      this._showOverallUptime = value.showOverallUptime;
      this._showUptimePercentage = value.showUptimePercentage;
    }
  }

  // enable_details_page - computed: true, optional: true, required: false
  private _enableDetailsPage?: boolean | cdktf.IResolvable; 
  public get enableDetailsPage() {
    return this.getBooleanAttribute('enable_details_page');
  }
  public set enableDetailsPage(value: boolean | cdktf.IResolvable) {
    this._enableDetailsPage = value;
  }
  public resetEnableDetailsPage() {
    this._enableDetailsPage = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get enableDetailsPageInput() {
    return this._enableDetailsPage;
  }

  // enable_floating_status - computed: true, optional: true, required: false
  private _enableFloatingStatus?: boolean | cdktf.IResolvable; 
  public get enableFloatingStatus() {
    return this.getBooleanAttribute('enable_floating_status');
  }
  public set enableFloatingStatus(value: boolean | cdktf.IResolvable) {
    this._enableFloatingStatus = value;
  }
  public resetEnableFloatingStatus() {
    this._enableFloatingStatus = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get enableFloatingStatusInput() {
    return this._enableFloatingStatus;
  }

  // hide_paused_monitors - computed: true, optional: true, required: false
  private _hidePausedMonitors?: boolean | cdktf.IResolvable; 
  public get hidePausedMonitors() {
    return this.getBooleanAttribute('hide_paused_monitors');
  }
  public set hidePausedMonitors(value: boolean | cdktf.IResolvable) {
    this._hidePausedMonitors = value;
  }
  public resetHidePausedMonitors() {
    this._hidePausedMonitors = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get hidePausedMonitorsInput() {
    return this._hidePausedMonitors;
  }

  // show_bars - computed: true, optional: true, required: false
  private _showBars?: boolean | cdktf.IResolvable; 
  public get showBars() {
    return this.getBooleanAttribute('show_bars');
  }
  public set showBars(value: boolean | cdktf.IResolvable) {
    this._showBars = value;
  }
  public resetShowBars() {
    this._showBars = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get showBarsInput() {
    return this._showBars;
  }

  // show_monitor_url - computed: true, optional: true, required: false
  private _showMonitorUrl?: boolean | cdktf.IResolvable; 
  public get showMonitorUrl() {
    return this.getBooleanAttribute('show_monitor_url');
  }
  public set showMonitorUrl(value: boolean | cdktf.IResolvable) {
    this._showMonitorUrl = value;
  }
  public resetShowMonitorUrl() {
    this._showMonitorUrl = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get showMonitorUrlInput() {
    return this._showMonitorUrl;
  }

  // show_outage_details - computed: true, optional: true, required: false
  private _showOutageDetails?: boolean | cdktf.IResolvable; 
  public get showOutageDetails() {
    return this.getBooleanAttribute('show_outage_details');
  }
  public set showOutageDetails(value: boolean | cdktf.IResolvable) {
    this._showOutageDetails = value;
  }
  public resetShowOutageDetails() {
    this._showOutageDetails = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get showOutageDetailsInput() {
    return this._showOutageDetails;
  }

  // show_outage_updates - computed: true, optional: true, required: false
  private _showOutageUpdates?: boolean | cdktf.IResolvable; 
  public get showOutageUpdates() {
    return this.getBooleanAttribute('show_outage_updates');
  }
  public set showOutageUpdates(value: boolean | cdktf.IResolvable) {
    this._showOutageUpdates = value;
  }
  public resetShowOutageUpdates() {
    this._showOutageUpdates = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get showOutageUpdatesInput() {
    return this._showOutageUpdates;
  }

  // show_overall_uptime - computed: true, optional: true, required: false
  private _showOverallUptime?: boolean | cdktf.IResolvable; 
  public get showOverallUptime() {
    return this.getBooleanAttribute('show_overall_uptime');
  }
  public set showOverallUptime(value: boolean | cdktf.IResolvable) {
    this._showOverallUptime = value;
  }
  public resetShowOverallUptime() {
    this._showOverallUptime = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get showOverallUptimeInput() {
    return this._showOverallUptime;
  }

  // show_uptime_percentage - computed: true, optional: true, required: false
  private _showUptimePercentage?: boolean | cdktf.IResolvable; 
  public get showUptimePercentage() {
    return this.getBooleanAttribute('show_uptime_percentage');
  }
  public set showUptimePercentage(value: boolean | cdktf.IResolvable) {
    this._showUptimePercentage = value;
  }
  public resetShowUptimePercentage() {
    this._showUptimePercentage = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get showUptimePercentageInput() {
    return this._showUptimePercentage;
  }
}
export interface PspCustomSettingsFont {
  /**
  * Font family
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#family Psp#family}
  */
  readonly family?: string;
}

export function pspCustomSettingsFontToTerraform(struct?: PspCustomSettingsFont | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    family: cdktf.stringToTerraform(struct!.family),
  }
}


export function pspCustomSettingsFontToHclTerraform(struct?: PspCustomSettingsFont | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    family: {
      value: cdktf.stringToHclTerraform(struct!.family),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class PspCustomSettingsFontOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): PspCustomSettingsFont | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._family !== undefined) {
      hasAnyValues = true;
      internalValueResult.family = this._family;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: PspCustomSettingsFont | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._family = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._family = value.family;
    }
  }

  // family - computed: true, optional: true, required: false
  private _family?: string; 
  public get family() {
    return this.getStringAttribute('family');
  }
  public set family(value: string) {
    this._family = value;
  }
  public resetFamily() {
    this._family = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get familyInput() {
    return this._family;
  }
}
export interface PspCustomSettingsPage {
  /**
  * Page density
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#density Psp#density}
  */
  readonly density?: string;
  /**
  * Page layout
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#layout Psp#layout}
  */
  readonly layout?: string;
  /**
  * Show monitors under their assigned monitor groups. Set false to disable grouping. When omitted, the existing remote setting is left unchanged.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#show_monitor_groups Psp#show_monitor_groups}
  */
  readonly showMonitorGroups?: boolean | cdktf.IResolvable;
  /**
  * Page theme
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#theme Psp#theme}
  */
  readonly theme?: string;
}

export function pspCustomSettingsPageToTerraform(struct?: PspCustomSettingsPage | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    density: cdktf.stringToTerraform(struct!.density),
    layout: cdktf.stringToTerraform(struct!.layout),
    show_monitor_groups: cdktf.booleanToTerraform(struct!.showMonitorGroups),
    theme: cdktf.stringToTerraform(struct!.theme),
  }
}


export function pspCustomSettingsPageToHclTerraform(struct?: PspCustomSettingsPage | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    density: {
      value: cdktf.stringToHclTerraform(struct!.density),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    layout: {
      value: cdktf.stringToHclTerraform(struct!.layout),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    show_monitor_groups: {
      value: cdktf.booleanToHclTerraform(struct!.showMonitorGroups),
      isBlock: false,
      type: "simple",
      storageClassType: "boolean",
    },
    theme: {
      value: cdktf.stringToHclTerraform(struct!.theme),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class PspCustomSettingsPageOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): PspCustomSettingsPage | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._density !== undefined) {
      hasAnyValues = true;
      internalValueResult.density = this._density;
    }
    if (this._layout !== undefined) {
      hasAnyValues = true;
      internalValueResult.layout = this._layout;
    }
    if (this._showMonitorGroups !== undefined) {
      hasAnyValues = true;
      internalValueResult.showMonitorGroups = this._showMonitorGroups;
    }
    if (this._theme !== undefined) {
      hasAnyValues = true;
      internalValueResult.theme = this._theme;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: PspCustomSettingsPage | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._density = undefined;
      this._layout = undefined;
      this._showMonitorGroups = undefined;
      this._theme = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._density = value.density;
      this._layout = value.layout;
      this._showMonitorGroups = value.showMonitorGroups;
      this._theme = value.theme;
    }
  }

  // density - computed: true, optional: true, required: false
  private _density?: string; 
  public get density() {
    return this.getStringAttribute('density');
  }
  public set density(value: string) {
    this._density = value;
  }
  public resetDensity() {
    this._density = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get densityInput() {
    return this._density;
  }

  // layout - computed: true, optional: true, required: false
  private _layout?: string; 
  public get layout() {
    return this.getStringAttribute('layout');
  }
  public set layout(value: string) {
    this._layout = value;
  }
  public resetLayout() {
    this._layout = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get layoutInput() {
    return this._layout;
  }

  // show_monitor_groups - computed: false, optional: true, required: false
  private _showMonitorGroups?: boolean | cdktf.IResolvable; 
  public get showMonitorGroups() {
    return this.getBooleanAttribute('show_monitor_groups');
  }
  public set showMonitorGroups(value: boolean | cdktf.IResolvable) {
    this._showMonitorGroups = value;
  }
  public resetShowMonitorGroups() {
    this._showMonitorGroups = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get showMonitorGroupsInput() {
    return this._showMonitorGroups;
  }

  // theme - computed: true, optional: true, required: false
  private _theme?: string; 
  public get theme() {
    return this.getStringAttribute('theme');
  }
  public set theme(value: string) {
    this._theme = value;
  }
  public resetTheme() {
    this._theme = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get themeInput() {
    return this._theme;
  }
}
export interface PspCustomSettings {
  /**
  * Color settings
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#colors Psp#colors}
  */
  readonly colors?: PspCustomSettingsColors;
  /**
  * Feature settings
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#features Psp#features}
  */
  readonly features?: PspCustomSettingsFeatures;
  /**
  * Font settings
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#font Psp#font}
  */
  readonly font?: PspCustomSettingsFont;
  /**
  * Page settings
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#page Psp#page}
  */
  readonly page?: PspCustomSettingsPage;
}

export function pspCustomSettingsToTerraform(struct?: PspCustomSettings | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    colors: pspCustomSettingsColorsToTerraform(struct!.colors),
    features: pspCustomSettingsFeaturesToTerraform(struct!.features),
    font: pspCustomSettingsFontToTerraform(struct!.font),
    page: pspCustomSettingsPageToTerraform(struct!.page),
  }
}


export function pspCustomSettingsToHclTerraform(struct?: PspCustomSettings | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    colors: {
      value: pspCustomSettingsColorsToHclTerraform(struct!.colors),
      isBlock: true,
      type: "struct",
      storageClassType: "PspCustomSettingsColors",
    },
    features: {
      value: pspCustomSettingsFeaturesToHclTerraform(struct!.features),
      isBlock: true,
      type: "struct",
      storageClassType: "PspCustomSettingsFeatures",
    },
    font: {
      value: pspCustomSettingsFontToHclTerraform(struct!.font),
      isBlock: true,
      type: "struct",
      storageClassType: "PspCustomSettingsFont",
    },
    page: {
      value: pspCustomSettingsPageToHclTerraform(struct!.page),
      isBlock: true,
      type: "struct",
      storageClassType: "PspCustomSettingsPage",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class PspCustomSettingsOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): PspCustomSettings | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._colors?.internalValue !== undefined) {
      hasAnyValues = true;
      internalValueResult.colors = this._colors?.internalValue;
    }
    if (this._features?.internalValue !== undefined) {
      hasAnyValues = true;
      internalValueResult.features = this._features?.internalValue;
    }
    if (this._font?.internalValue !== undefined) {
      hasAnyValues = true;
      internalValueResult.font = this._font?.internalValue;
    }
    if (this._page?.internalValue !== undefined) {
      hasAnyValues = true;
      internalValueResult.page = this._page?.internalValue;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: PspCustomSettings | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._colors.internalValue = undefined;
      this._features.internalValue = undefined;
      this._font.internalValue = undefined;
      this._page.internalValue = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._colors.internalValue = value.colors;
      this._features.internalValue = value.features;
      this._font.internalValue = value.font;
      this._page.internalValue = value.page;
    }
  }

  // colors - computed: false, optional: true, required: false
  private _colors = new PspCustomSettingsColorsOutputReference(this, "colors");
  public get colors() {
    return this._colors;
  }
  public putColors(value: PspCustomSettingsColors) {
    this._colors.internalValue = value;
  }
  public resetColors() {
    this._colors.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get colorsInput() {
    return this._colors.internalValue;
  }

  // features - computed: false, optional: true, required: false
  private _features = new PspCustomSettingsFeaturesOutputReference(this, "features");
  public get features() {
    return this._features;
  }
  public putFeatures(value: PspCustomSettingsFeatures) {
    this._features.internalValue = value;
  }
  public resetFeatures() {
    this._features.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get featuresInput() {
    return this._features.internalValue;
  }

  // font - computed: false, optional: true, required: false
  private _font = new PspCustomSettingsFontOutputReference(this, "font");
  public get font() {
    return this._font;
  }
  public putFont(value: PspCustomSettingsFont) {
    this._font.internalValue = value;
  }
  public resetFont() {
    this._font.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get fontInput() {
    return this._font.internalValue;
  }

  // page - computed: false, optional: true, required: false
  private _page = new PspCustomSettingsPageOutputReference(this, "page");
  public get page() {
    return this._page;
  }
  public putPage(value: PspCustomSettingsPage) {
    this._page.internalValue = value;
  }
  public resetPage() {
    this._page.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get pageInput() {
    return this._page.internalValue;
  }
}

/**
* Represents a {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp uptimerobot_psp}
*/
export class Psp extends cdktf.TerraformResource {

  // =================
  // STATIC PROPERTIES
  // =================
  public static readonly tfResourceType = "uptimerobot_psp";

  // ==============
  // STATIC Methods
  // ==============
  /**
  * Generates CDKTF code for importing a Psp resource upon running "cdktf plan <stack-name>"
  * @param scope The scope in which to define this construct
  * @param importToId The construct id used in the generated config for the Psp to import
  * @param importFromId The id of the existing Psp that should be imported. Refer to the {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp#import import section} in the documentation of this resource for the id to use
  * @param provider? Optional instance of the provider where the Psp to import is found
  */
  public static generateConfigForImport(scope: Construct, importToId: string, importFromId: string, provider?: cdktf.TerraformProvider) {
        return new cdktf.ImportableResource(scope, importToId, { terraformResourceType: "uptimerobot_psp", importId: importFromId, provider });
      }

  // ===========
  // INITIALIZER
  // ===========

  /**
  * Create a new {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp uptimerobot_psp} Resource
  *
  * @param scope The scope in which to define this construct
  * @param id The scoped construct ID. Must be unique amongst siblings in the same scope
  * @param options PspConfig
  */
  public constructor(scope: Construct, id: string, config: PspConfig) {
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
    this._autoAddMonitors = config.autoAddMonitors;
    this._customDomain = config.customDomain;
    this._customSettings.internalValue = config.customSettings;
    this._gaCode = config.gaCode;
    this._hideUrlLinks = config.hideUrlLinks;
    this._homepageLink = config.homepageLink;
    this._icon = config.icon;
    this._logo = config.logo;
    this._monitorIds = config.monitorIds;
    this._monitorSort = config.monitorSort;
    this._name = config.name;
    this._noIndex = config.noIndex;
    this._password = config.password;
    this._pinnedAnnouncementId = config.pinnedAnnouncementId;
    this._shareAnalyticsConsent = config.shareAnalyticsConsent;
    this._showCookieBar = config.showCookieBar;
    this._status = config.status;
    this._subscription = config.subscription;
    this._tagIds = config.tagIds;
    this._useSmallCookieConsentModal = config.useSmallCookieConsentModal;
  }

  // ==========
  // ATTRIBUTES
  // ==========

  // auto_add_monitors - computed: true, optional: true, required: false
  private _autoAddMonitors?: boolean | cdktf.IResolvable; 
  public get autoAddMonitors() {
    return this.getBooleanAttribute('auto_add_monitors');
  }
  public set autoAddMonitors(value: boolean | cdktf.IResolvable) {
    this._autoAddMonitors = value;
  }
  public resetAutoAddMonitors() {
    this._autoAddMonitors = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get autoAddMonitorsInput() {
    return this._autoAddMonitors;
  }

  // custom_domain - computed: true, optional: true, required: false
  private _customDomain?: string; 
  public get customDomain() {
    return this.getStringAttribute('custom_domain');
  }
  public set customDomain(value: string) {
    this._customDomain = value;
  }
  public resetCustomDomain() {
    this._customDomain = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get customDomainInput() {
    return this._customDomain;
  }

  // custom_settings - computed: false, optional: true, required: false
  private _customSettings = new PspCustomSettingsOutputReference(this, "custom_settings");
  public get customSettings() {
    return this._customSettings;
  }
  public putCustomSettings(value: PspCustomSettings) {
    this._customSettings.internalValue = value;
  }
  public resetCustomSettings() {
    this._customSettings.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get customSettingsInput() {
    return this._customSettings.internalValue;
  }

  // ga_code - computed: true, optional: true, required: false
  private _gaCode?: string; 
  public get gaCode() {
    return this.getStringAttribute('ga_code');
  }
  public set gaCode(value: string) {
    this._gaCode = value;
  }
  public resetGaCode() {
    this._gaCode = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get gaCodeInput() {
    return this._gaCode;
  }

  // hide_url_links - computed: true, optional: true, required: false
  private _hideUrlLinks?: boolean | cdktf.IResolvable; 
  public get hideUrlLinks() {
    return this.getBooleanAttribute('hide_url_links');
  }
  public set hideUrlLinks(value: boolean | cdktf.IResolvable) {
    this._hideUrlLinks = value;
  }
  public resetHideUrlLinks() {
    this._hideUrlLinks = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get hideUrlLinksInput() {
    return this._hideUrlLinks;
  }

  // homepage_link - computed: true, optional: true, required: false
  private _homepageLink?: string; 
  public get homepageLink() {
    return this.getStringAttribute('homepage_link');
  }
  public set homepageLink(value: string) {
    this._homepageLink = value;
  }
  public resetHomepageLink() {
    this._homepageLink = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get homepageLinkInput() {
    return this._homepageLink;
  }

  // icon - computed: true, optional: true, required: false
  private _icon?: string; 
  public get icon() {
    return this.getStringAttribute('icon');
  }
  public set icon(value: string) {
    this._icon = value;
  }
  public resetIcon() {
    this._icon = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get iconInput() {
    return this._icon;
  }

  // id - computed: true, optional: false, required: false
  public get id() {
    return this.getStringAttribute('id');
  }

  // is_password_set - computed: true, optional: false, required: false
  public get isPasswordSet() {
    return this.getBooleanAttribute('is_password_set');
  }

  // logo - computed: true, optional: true, required: false
  private _logo?: string; 
  public get logo() {
    return this.getStringAttribute('logo');
  }
  public set logo(value: string) {
    this._logo = value;
  }
  public resetLogo() {
    this._logo = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get logoInput() {
    return this._logo;
  }

  // monitor_ids - computed: true, optional: true, required: false
  private _monitorIds?: number[]; 
  public get monitorIds() {
    return cdktf.Token.asNumberList(cdktf.Fn.tolist(this.getNumberListAttribute('monitor_ids')));
  }
  public set monitorIds(value: number[]) {
    this._monitorIds = value;
  }
  public resetMonitorIds() {
    this._monitorIds = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get monitorIdsInput() {
    return this._monitorIds;
  }

  // monitor_sort - computed: true, optional: true, required: false
  private _monitorSort?: string; 
  public get monitorSort() {
    return this.getStringAttribute('monitor_sort');
  }
  public set monitorSort(value: string) {
    this._monitorSort = value;
  }
  public resetMonitorSort() {
    this._monitorSort = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get monitorSortInput() {
    return this._monitorSort;
  }

  // monitors_count - computed: true, optional: false, required: false
  public get monitorsCount() {
    return this.getNumberAttribute('monitors_count');
  }

  // name - computed: false, optional: false, required: true
  private _name?: string; 
  public get name() {
    return this.getStringAttribute('name');
  }
  public set name(value: string) {
    this._name = value;
  }
  // Temporarily expose input value. Use with caution.
  public get nameInput() {
    return this._name;
  }

  // no_index - computed: true, optional: true, required: false
  private _noIndex?: boolean | cdktf.IResolvable; 
  public get noIndex() {
    return this.getBooleanAttribute('no_index');
  }
  public set noIndex(value: boolean | cdktf.IResolvable) {
    this._noIndex = value;
  }
  public resetNoIndex() {
    this._noIndex = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get noIndexInput() {
    return this._noIndex;
  }

  // password - computed: true, optional: true, required: false
  private _password?: string; 
  public get password() {
    return this.getStringAttribute('password');
  }
  public set password(value: string) {
    this._password = value;
  }
  public resetPassword() {
    this._password = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get passwordInput() {
    return this._password;
  }

  // pinned_announcement_id - computed: true, optional: true, required: false
  private _pinnedAnnouncementId?: number; 
  public get pinnedAnnouncementId() {
    return this.getNumberAttribute('pinned_announcement_id');
  }
  public set pinnedAnnouncementId(value: number) {
    this._pinnedAnnouncementId = value;
  }
  public resetPinnedAnnouncementId() {
    this._pinnedAnnouncementId = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get pinnedAnnouncementIdInput() {
    return this._pinnedAnnouncementId;
  }

  // share_analytics_consent - computed: true, optional: true, required: false
  private _shareAnalyticsConsent?: boolean | cdktf.IResolvable; 
  public get shareAnalyticsConsent() {
    return this.getBooleanAttribute('share_analytics_consent');
  }
  public set shareAnalyticsConsent(value: boolean | cdktf.IResolvable) {
    this._shareAnalyticsConsent = value;
  }
  public resetShareAnalyticsConsent() {
    this._shareAnalyticsConsent = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get shareAnalyticsConsentInput() {
    return this._shareAnalyticsConsent;
  }

  // show_cookie_bar - computed: true, optional: true, required: false
  private _showCookieBar?: boolean | cdktf.IResolvable; 
  public get showCookieBar() {
    return this.getBooleanAttribute('show_cookie_bar');
  }
  public set showCookieBar(value: boolean | cdktf.IResolvable) {
    this._showCookieBar = value;
  }
  public resetShowCookieBar() {
    this._showCookieBar = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get showCookieBarInput() {
    return this._showCookieBar;
  }

  // status - computed: true, optional: true, required: false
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

  // subscription - computed: true, optional: true, required: false
  private _subscription?: boolean | cdktf.IResolvable; 
  public get subscription() {
    return this.getBooleanAttribute('subscription');
  }
  public set subscription(value: boolean | cdktf.IResolvable) {
    this._subscription = value;
  }
  public resetSubscription() {
    this._subscription = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get subscriptionInput() {
    return this._subscription;
  }

  // tag_ids - computed: true, optional: true, required: false
  private _tagIds?: number[]; 
  public get tagIds() {
    return cdktf.Token.asNumberList(cdktf.Fn.tolist(this.getNumberListAttribute('tag_ids')));
  }
  public set tagIds(value: number[]) {
    this._tagIds = value;
  }
  public resetTagIds() {
    this._tagIds = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get tagIdsInput() {
    return this._tagIds;
  }

  // url_key - computed: true, optional: false, required: false
  public get urlKey() {
    return this.getStringAttribute('url_key');
  }

  // use_small_cookie_consent_modal - computed: true, optional: true, required: false
  private _useSmallCookieConsentModal?: boolean | cdktf.IResolvable; 
  public get useSmallCookieConsentModal() {
    return this.getBooleanAttribute('use_small_cookie_consent_modal');
  }
  public set useSmallCookieConsentModal(value: boolean | cdktf.IResolvable) {
    this._useSmallCookieConsentModal = value;
  }
  public resetUseSmallCookieConsentModal() {
    this._useSmallCookieConsentModal = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get useSmallCookieConsentModalInput() {
    return this._useSmallCookieConsentModal;
  }

  // =========
  // SYNTHESIS
  // =========

  protected synthesizeAttributes(): { [name: string]: any } {
    return {
      auto_add_monitors: cdktf.booleanToTerraform(this._autoAddMonitors),
      custom_domain: cdktf.stringToTerraform(this._customDomain),
      custom_settings: pspCustomSettingsToTerraform(this._customSettings.internalValue),
      ga_code: cdktf.stringToTerraform(this._gaCode),
      hide_url_links: cdktf.booleanToTerraform(this._hideUrlLinks),
      homepage_link: cdktf.stringToTerraform(this._homepageLink),
      icon: cdktf.stringToTerraform(this._icon),
      logo: cdktf.stringToTerraform(this._logo),
      monitor_ids: cdktf.listMapper(cdktf.numberToTerraform, false)(this._monitorIds),
      monitor_sort: cdktf.stringToTerraform(this._monitorSort),
      name: cdktf.stringToTerraform(this._name),
      no_index: cdktf.booleanToTerraform(this._noIndex),
      password: cdktf.stringToTerraform(this._password),
      pinned_announcement_id: cdktf.numberToTerraform(this._pinnedAnnouncementId),
      share_analytics_consent: cdktf.booleanToTerraform(this._shareAnalyticsConsent),
      show_cookie_bar: cdktf.booleanToTerraform(this._showCookieBar),
      status: cdktf.stringToTerraform(this._status),
      subscription: cdktf.booleanToTerraform(this._subscription),
      tag_ids: cdktf.listMapper(cdktf.numberToTerraform, false)(this._tagIds),
      use_small_cookie_consent_modal: cdktf.booleanToTerraform(this._useSmallCookieConsentModal),
    };
  }

  protected synthesizeHclAttributes(): { [name: string]: any } {
    const attrs = {
      auto_add_monitors: {
        value: cdktf.booleanToHclTerraform(this._autoAddMonitors),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      custom_domain: {
        value: cdktf.stringToHclTerraform(this._customDomain),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      custom_settings: {
        value: pspCustomSettingsToHclTerraform(this._customSettings.internalValue),
        isBlock: true,
        type: "struct",
        storageClassType: "PspCustomSettings",
      },
      ga_code: {
        value: cdktf.stringToHclTerraform(this._gaCode),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      hide_url_links: {
        value: cdktf.booleanToHclTerraform(this._hideUrlLinks),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      homepage_link: {
        value: cdktf.stringToHclTerraform(this._homepageLink),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      icon: {
        value: cdktf.stringToHclTerraform(this._icon),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      logo: {
        value: cdktf.stringToHclTerraform(this._logo),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      monitor_ids: {
        value: cdktf.listMapperHcl(cdktf.numberToHclTerraform, false)(this._monitorIds),
        isBlock: false,
        type: "set",
        storageClassType: "numberList",
      },
      monitor_sort: {
        value: cdktf.stringToHclTerraform(this._monitorSort),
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
      no_index: {
        value: cdktf.booleanToHclTerraform(this._noIndex),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      password: {
        value: cdktf.stringToHclTerraform(this._password),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      pinned_announcement_id: {
        value: cdktf.numberToHclTerraform(this._pinnedAnnouncementId),
        isBlock: false,
        type: "simple",
        storageClassType: "number",
      },
      share_analytics_consent: {
        value: cdktf.booleanToHclTerraform(this._shareAnalyticsConsent),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      show_cookie_bar: {
        value: cdktf.booleanToHclTerraform(this._showCookieBar),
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
      subscription: {
        value: cdktf.booleanToHclTerraform(this._subscription),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      tag_ids: {
        value: cdktf.listMapperHcl(cdktf.numberToHclTerraform, false)(this._tagIds),
        isBlock: false,
        type: "set",
        storageClassType: "numberList",
      },
      use_small_cookie_consent_modal: {
        value: cdktf.booleanToHclTerraform(this._useSmallCookieConsentModal),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
    };

    // remove undefined attributes
    return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined ))
  }
}
