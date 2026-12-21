// https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor
// generated from terraform resource schema

import { Construct } from 'constructs';
import * as cdktf from 'cdktf';

// Configuration

export interface MonitorConfig extends cdktf.TerraformMetaArguments {
  /**
  * 
  * Alert contacts and integrations assigned to this monitor.
  * 
  * **Semantics**
  * - Terraform sends exactly what you specify; the provider does not inject hidden defaults.
  * - Each notification method has its own alert-contact id. For example, email and iOS mobile push are separate ids; include every id returned by `GET /user/alert-contacts` that should be checked for the monitor.
  * - Integrations such as PagerDuty, Slack, webhook, Telegram, Discord, and similar channels are assigned here too. Use the integration ID as `alert_contact_id`; `threshold` is the delay in minutes before the first notification after the monitor is DOWN, and `recurrence` is the repeat interval in minutes while the incident remains open.
  * - **Free plan**: set `threshold = 0`, `recurrence = 0`.
  * - **Paid plans**: any non-negative minutes for both fields.
  * 
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#assigned_alert_contacts Monitor#assigned_alert_contacts}
  */
  readonly assignedAlertContacts?: MonitorAssignedAlertContacts[] | cdktf.IResolvable;
  /**
  * Authentication type. Allowed: NONE, HTTP_BASIC, DIGEST, BEARER.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#auth_type Monitor#auth_type}
  */
  readonly authType?: string;
  /**
  * If true, monitor checks SSL certificate errors (hostname mismatch, invalid chain, etc.).
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#check_ssl_errors Monitor#check_ssl_errors}
  */
  readonly checkSslErrors?: boolean | cdktf.IResolvable;
  /**
  * 
  * Advanced monitor configuration.
  * 
  * **Semantics**
  * - **Omit** the block → **preserve** remote values (no change). *(Exception: DNS/API on create require `config`.)*
  * - `config = {}` (empty block) → treat as **managed but keep** current remote values.
  * - `ssl_expiration_period_days = []` → **clear** days on the server; non-empty list sets exactly those days (max 10).
  * - Omit `ip_version` to preserve the remote value; set `ip_version = ""` to clear it and return to the API default dual-stack behavior.
  * - Omit `application_error_retries` to preserve the remote value; set `application_error_retries = null` to clear the remote override so the API applies its own default. Connection errors always retry (this setting only governs application/content failures).
  * 
  * **Validation**
  * - For `type = "DNS"` on create, `config` is required (use `config = {}` for defaults).
  * - For `type = "API"` on create, set `config.api_assertions` with `logic` and 1-5 `checks`.
  * - `dns_records` is only valid for DNS monitors.
  * - `config.ssl_expiration_period_days` is only valid for HTTP/KEYWORD/API monitors.
  * - `ip_version` is only valid for HTTP/KEYWORD/PING/PORT/API/UDP monitors.
  * - `config.api_assertions` is only valid for API monitors.
  * - `config.udp` is only valid for UDP monitors.
  * - `config.application_error_retries` is only valid for HTTP/KEYWORD/API monitors and must be 0..3.
  * - Top-level `ssl_expiration_reminder` and `check_ssl_errors` are valid for HTTPS URLs on HTTP/KEYWORD/API monitors.
  * 
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#config Monitor#config}
  */
  readonly config?: MonitorConfigA;
  /**
  * Custom key-value metadata for the monitor.
  * 
  * - Max 20 keys.
  * - Keys may contain letters, numbers, underscores, and hyphens, up to 64 characters.
  * - Values may be up to 255 characters.
  * - Omit the attribute to leave custom fields unmanaged. Set `{}` to clear managed custom fields.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#custom_fields Monitor#custom_fields}
  */
  readonly customFields?: { [key: string]: string };
  /**
  * Custom HTTP headers as key:value. **Keys are case-insensitive.** The provider normalizes keys to **lower-case** on read and during planning to avoid false diffs. Tip: add keys in lower-case (e.g., `"content-type" = "application/json"`).
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#custom_http_headers Monitor#custom_http_headers}
  */
  readonly customHttpHeaders?: { [key: string]: string };
  /**
  * Whether to enable domain expiration reminders
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#domain_expiration_reminder Monitor#domain_expiration_reminder}
  */
  readonly domainExpirationReminder?: boolean | cdktf.IResolvable;
  /**
  * Whether to follow redirections
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#follow_redirections Monitor#follow_redirections}
  */
  readonly followRedirections?: boolean | cdktf.IResolvable;
  /**
  * The grace period (in seconds). Only for HEARTBEAT monitors
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#grace_period Monitor#grace_period}
  */
  readonly gracePeriod?: number;
  /**
  * Monitor group ID to assign monitor to. Use 0 for default group.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#group_id Monitor#group_id}
  */
  readonly groupId?: number;
  /**
  * The HTTP method type (HEAD, GET, POST, PUT, PATCH, DELETE, OPTIONS, QUERY). HEAD is not supported for API monitors; use HTTP monitors for status/header-only HEAD checks.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#http_method_type Monitor#http_method_type}
  */
  readonly httpMethodType?: string;
  /**
  * The password for HTTP authentication. Omit or set null to preserve the remote password; set an empty string to clear it. The provider retains configured passwords in state but does not read passwords from the API.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#http_password Monitor#http_password}
  */
  readonly httpPassword?: string;
  /**
  * The username for HTTP authentication. Omit or set null to preserve the remote username; set an empty string to clear it.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#http_username Monitor#http_username}
  */
  readonly httpUsername?: string;
  /**
  * Interval for the monitoring check (in seconds). HEARTBEAT monitors support at most 2678400 seconds (31 days).
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#interval Monitor#interval}
  */
  readonly interval: number;
  /**
  * Controls monitor run state. Set true to pause, false to start. Omit to preserve remote state (unmanaged).
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#is_paused Monitor#is_paused}
  */
  readonly isPaused?: boolean | cdktf.IResolvable;
  /**
  * Case sensitivity for keyword. One of: CaseSensitive, CaseInsensitive. Omit to leave server as-is.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#keyword_case_type Monitor#keyword_case_type}
  */
  readonly keywordCaseType?: string;
  /**
  * The type of keyword check (ALERT_EXISTS, ALERT_NOT_EXISTS)
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#keyword_type Monitor#keyword_type}
  */
  readonly keywordType?: string;
  /**
  * The keyword to search for
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#keyword_value Monitor#keyword_value}
  */
  readonly keywordValue?: string;
  /**
  * 
  * 					Omit maintenance_window_ids or set it to null to preserve existing maintenance windows on update.
  * 					To clear maintenance windows, set maintenance_window_ids = []. To manage them, set the exact IDs.
  * 				
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#maintenance_window_ids Monitor#maintenance_window_ids}
  */
  readonly maintenanceWindowIds?: number[];
  /**
  * 
  * 				Tip: Write names as plain text (do not use HTML entities like `&amp;`). UptimeRobot may return HTML-escaped values; the provider normalizes them to plain text on read/import.
  * 				
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#name Monitor#name}
  */
  readonly name: string;
  /**
  * The port to monitor
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#port Monitor#port}
  */
  readonly port?: number;
  /**
  * Condition that triggers an alert for PORT monitors: CLOSED (default) alerts when the port becomes unreachable, OPEN alerts when the port becomes reachable. Only valid when type = "PORT".
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#port_alert_condition Monitor#port_alert_condition}
  */
  readonly portAlertCondition?: string;
  /**
  * JSON body (use jsonencode). Mutually exclusive with post_value_kv.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#post_value_data Monitor#post_value_data}
  */
  readonly postValueData?: string;
  /**
  * Key/Value body for application/x-www-form-urlencoded. Mutually exclusive with post_value_data.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#post_value_kv Monitor#post_value_kv}
  */
  readonly postValueKv?: { [key: string]: string };
  /**
  * Multi-region monitor settings. Uses the API v3 `regionData` object.
  * 
  * - `regions` selects the active monitoring regions: `na`, `eu`, `as`, `oc`. Required unless `auto_select` is `true`.
  * - `auto_select` lets UptimeRobot choose the monitoring region automatically. When `true`, `regions` can be omitted and the provider sends the API-required carrier region without managing it. When omitted or `false`, configured `regions` are used as manually selected regions.
  * - `thresholds` optionally sets per-region response-time thresholds in milliseconds. Keys must use the exact lowercase codes `na`, `eu`, `as`, or `oc`, without whitespace, and must be selected regions. Values must be between `0` and `60000`.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#region_data Monitor#region_data}
  */
  readonly regionData?: MonitorRegionData;
  /**
  * Legacy single region for monitoring: na (North America), eu (Europe), as (Asia), oc (Oceania). Use region_data for new multi-region monitor settings.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#regional_data Monitor#regional_data}
  */
  readonly regionalData?: string;
  /**
  * Response time threshold in milliseconds. Response time over this threshold will trigger an incident
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#response_time_threshold Monitor#response_time_threshold}
  */
  readonly responseTimeThreshold?: number;
  /**
  * How the response time threshold is set: `off`, `manual` or `auto`.
  * 
  * - `auto` lets UptimeRobot derive a threshold for each region from that region's own response time history and keep it up to date. It requires slow response alert access and automatic thresholds enabled for the account; otherwise the API rejects the apply. Upgrading the provider does not enable this account feature. `response_time_threshold` and `region_data.thresholds` must not be set, and the computed `auto_thresholds` shows the state of each region. A region without enough history yet is still learning and sends no slow response alerts.
  * - `manual` uses the thresholds you set in `response_time_threshold` or `region_data.thresholds`, and needs at least one positive value. When you switch a monitor from `auto` to `manual`, set a threshold for every selected region: regions without one get a default. For automatically selected regions, omit `region_data.thresholds` and use `response_time_threshold`; an explicitly empty map would conflict with the thresholds the API fills.
  * - `off` disables slow response alerts. `region_data.thresholds` must then be empty or unset, and zero values are refused too.
  * 
  * `auto` and `manual` are not available for HEARTBEAT, DNS and VISUAL_COMPARISON monitors, which have no slow response alert. With `auto`, `region_data.thresholds` must not be set at all, not even as an empty map. When omitted, the mode is unmanaged: the monitor keeps its mode, except that a positive `response_time_threshold` or `region_data.thresholds` value switches a monitor in `auto` to `manual`, so a configuration that sets `response_time_threshold` on a monitor that was switched to `auto` outside Terraform changes it back to `manual` on the next apply.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#response_time_threshold_mode Monitor#response_time_threshold_mode}
  */
  readonly responseTimeThresholdMode?: string;
  /**
  * Whether to enable SSL expiration reminders
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#ssl_expiration_reminder Monitor#ssl_expiration_reminder}
  */
  readonly sslExpirationReminder?: boolean | cdktf.IResolvable;
  /**
  * The expected HTTP response codes. If not set API applies defaults.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#success_http_response_codes Monitor#success_http_response_codes}
  */
  readonly successHttpResponseCodes?: string[];
  /**
  * Tags for the monitor. Must be lowercase. Duplicates are removed by set semantics.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#tags Monitor#tags}
  */
  readonly tags?: string[];
  /**
  * Timeout for the check (in seconds). Not applicable for HEARTBEAT; ignored for DNS. If omitted, default value 30 is used.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#timeout Monitor#timeout}
  */
  readonly timeout?: number;
  /**
  * Type of the monitor (HTTP, KEYWORD, PING, PORT, HEARTBEAT, DNS, API, UDP)
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#type Monitor#type}
  */
  readonly type: string;
  /**
  * For **HEARTBEAT**, omit `url` and read the generated URL from state after creation or import. All other monitor types require `url`.
  * 
  *   For **PING**, **PORT** and **UDP**, use a bare hostname or IP address. UptimeRobot ignores the scheme, path, query and fragment. For example, `https://example.com/health` checks only the host `example.com`. The provider warns at plan time when it ignores URL components. An inline port is part of the stored target. Set `port` separately for **PORT** and **UDP** to select the port to check.
  * 
  *   The provider preserves equivalent configured URLs in state. When either URL has a scheme, the provider ignores ASCII host case. Two bare hosts are compared exactly. For **HTTP**, **KEYWORD** and **API**, path, query and userinfo case remains significant. Use a lowercase scheme and ASCII host to avoid a case warning.
  * 
  *   Write `url` as plain text. Use `&` instead of `&amp;`. The provider decodes HTML entities returned by UptimeRobot on read and import.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#url Monitor#url}
  */
  readonly url?: string;
}
export interface MonitorAssignedAlertContacts {
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#alert_contact_id Monitor#alert_contact_id}
  */
  readonly alertContactId: string;
  /**
  * Repeat interval (in minutes) for subsequent notifications **while the incident lasts**.
  * 
  * - **Required by the API**
  * - `0` = no repeat (single notification)
  * - Any non-negative integer (minutes) on paid plans
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#recurrence Monitor#recurrence}
  */
  readonly recurrence: number;
  /**
  * Delay (in minutes) **after the monitor is DOWN** before notifying this contact.
  * 
  * - **Required by the API**
  * - `0` = notify immediately (Free plan must use `0`)
  * - Any non-negative integer (minutes) on paid plans
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#threshold Monitor#threshold}
  */
  readonly threshold: number;
}

export function monitorAssignedAlertContactsToTerraform(struct?: MonitorAssignedAlertContacts | cdktf.IResolvable): any {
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


export function monitorAssignedAlertContactsToHclTerraform(struct?: MonitorAssignedAlertContacts | cdktf.IResolvable): any {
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

export class MonitorAssignedAlertContactsOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): MonitorAssignedAlertContacts | cdktf.IResolvable | undefined {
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

  public set internalValue(value: MonitorAssignedAlertContacts | cdktf.IResolvable | undefined) {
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

  // alert_contact_id - computed: false, optional: false, required: true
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

  // recurrence - computed: false, optional: false, required: true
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

  // threshold - computed: false, optional: false, required: true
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

export class MonitorAssignedAlertContactsList extends cdktf.ComplexList {
  public internalValue? : MonitorAssignedAlertContacts[] | cdktf.IResolvable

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
  public get(index: number): MonitorAssignedAlertContactsOutputReference {
    return new MonitorAssignedAlertContactsOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface MonitorAutoThresholds {
}

export function monitorAutoThresholdsToTerraform(struct?: MonitorAutoThresholds): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
  }
}


export function monitorAutoThresholdsToHclTerraform(struct?: MonitorAutoThresholds): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
  };
  return attrs;
}

export class MonitorAutoThresholdsOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  * @param complexObjectKey the key of this item in the map
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string, complexObjectKey: string) {
    super(terraformResource, terraformAttribute, false, complexObjectKey);
  }

  public get internalValue(): MonitorAutoThresholds | undefined {
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: MonitorAutoThresholds | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
    }
  }

  // days_collected - computed: true, optional: false, required: false
  public get daysCollected() {
    return this.getNumberAttribute('days_collected');
  }

  // status - computed: true, optional: false, required: false
  public get status() {
    return this.getStringAttribute('status');
  }

  // threshold_ms - computed: true, optional: false, required: false
  public get thresholdMs() {
    return this.getNumberAttribute('threshold_ms');
  }

  // usual_ms - computed: true, optional: false, required: false
  public get usualMs() {
    return this.getNumberAttribute('usual_ms');
  }
}

export class MonitorAutoThresholdsMap extends cdktf.ComplexMap {

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  constructor(protected terraformResource: cdktf.IInterpolatingParent, protected terraformAttribute: string) {
    super(terraformResource, terraformAttribute)
  }

  /**
  * @param key the key of the item to return
  */
  public get(key: string): MonitorAutoThresholdsOutputReference {
    return new MonitorAutoThresholdsOutputReference(this.terraformResource, this.terraformAttribute, key);
  }
}
export interface MonitorConfigApiAssertionsChecks {
  /**
  * Comparison operator. Availability depends on the property source.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#comparison Monitor#comparison}
  */
  readonly comparison: string;
  /**
  * Assertion source and selector: safe Core JSONPath beginning with $, headers.<name>, status_code, or body.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#property Monitor#property}
  */
  readonly property: string;
  /**
  * Optional target as JSON. Use jsonencode(...) for strings, numbers, booleans, arrays, objects, or explicit null. Arrays and objects are supported for body-JSON equality and containment. Targets are redacted in plans, but remain stored in Terraform state; selector/property values are not sensitive.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#target Monitor#target}
  */
  readonly target?: string;
}

export function monitorConfigApiAssertionsChecksToTerraform(struct?: MonitorConfigApiAssertionsChecks | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    comparison: cdktf.stringToTerraform(struct!.comparison),
    property: cdktf.stringToTerraform(struct!.property),
    target: cdktf.stringToTerraform(struct!.target),
  }
}


export function monitorConfigApiAssertionsChecksToHclTerraform(struct?: MonitorConfigApiAssertionsChecks | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    comparison: {
      value: cdktf.stringToHclTerraform(struct!.comparison),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    property: {
      value: cdktf.stringToHclTerraform(struct!.property),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    target: {
      value: cdktf.stringToHclTerraform(struct!.target),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class MonitorConfigApiAssertionsChecksOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): MonitorConfigApiAssertionsChecks | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._comparison !== undefined) {
      hasAnyValues = true;
      internalValueResult.comparison = this._comparison;
    }
    if (this._property !== undefined) {
      hasAnyValues = true;
      internalValueResult.property = this._property;
    }
    if (this._target !== undefined) {
      hasAnyValues = true;
      internalValueResult.target = this._target;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: MonitorConfigApiAssertionsChecks | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._comparison = undefined;
      this._property = undefined;
      this._target = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._comparison = value.comparison;
      this._property = value.property;
      this._target = value.target;
    }
  }

  // comparison - computed: true, optional: false, required: true
  private _comparison?: string; 
  public get comparison() {
    return this.getStringAttribute('comparison');
  }
  public set comparison(value: string) {
    this._comparison = value;
  }
  // Temporarily expose input value. Use with caution.
  public get comparisonInput() {
    return this._comparison;
  }

  // property - computed: true, optional: false, required: true
  private _property?: string; 
  public get property() {
    return this.getStringAttribute('property');
  }
  public set property(value: string) {
    this._property = value;
  }
  // Temporarily expose input value. Use with caution.
  public get propertyInput() {
    return this._property;
  }

  // target - computed: true, optional: true, required: false
  private _target?: string; 
  public get target() {
    return this.getStringAttribute('target');
  }
  public set target(value: string) {
    this._target = value;
  }
  public resetTarget() {
    this._target = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get targetInput() {
    return this._target;
  }
}

export class MonitorConfigApiAssertionsChecksList extends cdktf.ComplexList {
  public internalValue? : MonitorConfigApiAssertionsChecks[] | cdktf.IResolvable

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
  public get(index: number): MonitorConfigApiAssertionsChecksOutputReference {
    return new MonitorConfigApiAssertionsChecksOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface MonitorConfigApiAssertions {
  /**
  * Duplicate-preserving, order-insensitive assertion checks. Reordering checks alone has no semantic effect.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#checks Monitor#checks}
  */
  readonly checks?: MonitorConfigApiAssertionsChecks[] | cdktf.IResolvable;
  /**
  * How checks are combined. Allowed: AND, OR.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#logic Monitor#logic}
  */
  readonly logic?: string;
}

export function monitorConfigApiAssertionsToTerraform(struct?: MonitorConfigApiAssertions | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    checks: cdktf.listMapper(monitorConfigApiAssertionsChecksToTerraform, false)(struct!.checks),
    logic: cdktf.stringToTerraform(struct!.logic),
  }
}


export function monitorConfigApiAssertionsToHclTerraform(struct?: MonitorConfigApiAssertions | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    checks: {
      value: cdktf.listMapperHcl(monitorConfigApiAssertionsChecksToHclTerraform, false)(struct!.checks),
      isBlock: true,
      type: "list",
      storageClassType: "MonitorConfigApiAssertionsChecksList",
    },
    logic: {
      value: cdktf.stringToHclTerraform(struct!.logic),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class MonitorConfigApiAssertionsOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): MonitorConfigApiAssertions | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._checks?.internalValue !== undefined) {
      hasAnyValues = true;
      internalValueResult.checks = this._checks?.internalValue;
    }
    if (this._logic !== undefined) {
      hasAnyValues = true;
      internalValueResult.logic = this._logic;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: MonitorConfigApiAssertions | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._checks.internalValue = undefined;
      this._logic = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._checks.internalValue = value.checks;
      this._logic = value.logic;
    }
  }

  // checks - computed: true, optional: true, required: false
  private _checks = new MonitorConfigApiAssertionsChecksList(this, "checks", false);
  public get checks() {
    return this._checks;
  }
  public putChecks(value: MonitorConfigApiAssertionsChecks[] | cdktf.IResolvable) {
    this._checks.internalValue = value;
  }
  public resetChecks() {
    this._checks.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get checksInput() {
    return this._checks.internalValue;
  }

  // logic - computed: true, optional: true, required: false
  private _logic?: string; 
  public get logic() {
    return this.getStringAttribute('logic');
  }
  public set logic(value: string) {
    this._logic = value;
  }
  public resetLogic() {
    this._logic = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get logicInput() {
    return this._logic;
  }
}
export interface MonitorConfigDnsRecords {
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#a Monitor#a}
  */
  readonly a?: string[];
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#aaaa Monitor#aaaa}
  */
  readonly aaaa?: string[];
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#cname Monitor#cname}
  */
  readonly cname?: string[];
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#dnskey Monitor#dnskey}
  */
  readonly dnskey?: string[];
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#ds Monitor#ds}
  */
  readonly ds?: string[];
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#mx Monitor#mx}
  */
  readonly mx?: string[];
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#ns Monitor#ns}
  */
  readonly ns?: string[];
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#nsec Monitor#nsec}
  */
  readonly nsec?: string[];
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#nsec3 Monitor#nsec3}
  */
  readonly nsec3?: string[];
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#ptr Monitor#ptr}
  */
  readonly ptr?: string[];
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#soa Monitor#soa}
  */
  readonly soa?: string[];
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#spf Monitor#spf}
  */
  readonly spf?: string[];
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#srv Monitor#srv}
  */
  readonly srv?: string[];
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#txt Monitor#txt}
  */
  readonly txt?: string[];
}

export function monitorConfigDnsRecordsToTerraform(struct?: MonitorConfigDnsRecords | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    a: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.a),
    aaaa: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.aaaa),
    cname: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.cname),
    dnskey: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.dnskey),
    ds: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.ds),
    mx: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.mx),
    ns: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.ns),
    nsec: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.nsec),
    nsec3: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.nsec3),
    ptr: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.ptr),
    soa: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.soa),
    spf: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.spf),
    srv: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.srv),
    txt: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.txt),
  }
}


export function monitorConfigDnsRecordsToHclTerraform(struct?: MonitorConfigDnsRecords | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    a: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.a),
      isBlock: false,
      type: "set",
      storageClassType: "stringList",
    },
    aaaa: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.aaaa),
      isBlock: false,
      type: "set",
      storageClassType: "stringList",
    },
    cname: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.cname),
      isBlock: false,
      type: "set",
      storageClassType: "stringList",
    },
    dnskey: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.dnskey),
      isBlock: false,
      type: "set",
      storageClassType: "stringList",
    },
    ds: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.ds),
      isBlock: false,
      type: "set",
      storageClassType: "stringList",
    },
    mx: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.mx),
      isBlock: false,
      type: "set",
      storageClassType: "stringList",
    },
    ns: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.ns),
      isBlock: false,
      type: "set",
      storageClassType: "stringList",
    },
    nsec: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.nsec),
      isBlock: false,
      type: "set",
      storageClassType: "stringList",
    },
    nsec3: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.nsec3),
      isBlock: false,
      type: "set",
      storageClassType: "stringList",
    },
    ptr: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.ptr),
      isBlock: false,
      type: "set",
      storageClassType: "stringList",
    },
    soa: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.soa),
      isBlock: false,
      type: "set",
      storageClassType: "stringList",
    },
    spf: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.spf),
      isBlock: false,
      type: "set",
      storageClassType: "stringList",
    },
    srv: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.srv),
      isBlock: false,
      type: "set",
      storageClassType: "stringList",
    },
    txt: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.txt),
      isBlock: false,
      type: "set",
      storageClassType: "stringList",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class MonitorConfigDnsRecordsOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): MonitorConfigDnsRecords | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._a !== undefined) {
      hasAnyValues = true;
      internalValueResult.a = this._a;
    }
    if (this._aaaa !== undefined) {
      hasAnyValues = true;
      internalValueResult.aaaa = this._aaaa;
    }
    if (this._cname !== undefined) {
      hasAnyValues = true;
      internalValueResult.cname = this._cname;
    }
    if (this._dnskey !== undefined) {
      hasAnyValues = true;
      internalValueResult.dnskey = this._dnskey;
    }
    if (this._ds !== undefined) {
      hasAnyValues = true;
      internalValueResult.ds = this._ds;
    }
    if (this._mx !== undefined) {
      hasAnyValues = true;
      internalValueResult.mx = this._mx;
    }
    if (this._ns !== undefined) {
      hasAnyValues = true;
      internalValueResult.ns = this._ns;
    }
    if (this._nsec !== undefined) {
      hasAnyValues = true;
      internalValueResult.nsec = this._nsec;
    }
    if (this._nsec3 !== undefined) {
      hasAnyValues = true;
      internalValueResult.nsec3 = this._nsec3;
    }
    if (this._ptr !== undefined) {
      hasAnyValues = true;
      internalValueResult.ptr = this._ptr;
    }
    if (this._soa !== undefined) {
      hasAnyValues = true;
      internalValueResult.soa = this._soa;
    }
    if (this._spf !== undefined) {
      hasAnyValues = true;
      internalValueResult.spf = this._spf;
    }
    if (this._srv !== undefined) {
      hasAnyValues = true;
      internalValueResult.srv = this._srv;
    }
    if (this._txt !== undefined) {
      hasAnyValues = true;
      internalValueResult.txt = this._txt;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: MonitorConfigDnsRecords | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._a = undefined;
      this._aaaa = undefined;
      this._cname = undefined;
      this._dnskey = undefined;
      this._ds = undefined;
      this._mx = undefined;
      this._ns = undefined;
      this._nsec = undefined;
      this._nsec3 = undefined;
      this._ptr = undefined;
      this._soa = undefined;
      this._spf = undefined;
      this._srv = undefined;
      this._txt = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._a = value.a;
      this._aaaa = value.aaaa;
      this._cname = value.cname;
      this._dnskey = value.dnskey;
      this._ds = value.ds;
      this._mx = value.mx;
      this._ns = value.ns;
      this._nsec = value.nsec;
      this._nsec3 = value.nsec3;
      this._ptr = value.ptr;
      this._soa = value.soa;
      this._spf = value.spf;
      this._srv = value.srv;
      this._txt = value.txt;
    }
  }

  // a - computed: true, optional: true, required: false
  private _a?: string[]; 
  public get a() {
    return cdktf.Fn.tolist(this.getListAttribute('a'));
  }
  public set a(value: string[]) {
    this._a = value;
  }
  public resetA() {
    this._a = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get aInput() {
    return this._a;
  }

  // aaaa - computed: true, optional: true, required: false
  private _aaaa?: string[]; 
  public get aaaa() {
    return cdktf.Fn.tolist(this.getListAttribute('aaaa'));
  }
  public set aaaa(value: string[]) {
    this._aaaa = value;
  }
  public resetAaaa() {
    this._aaaa = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get aaaaInput() {
    return this._aaaa;
  }

  // cname - computed: true, optional: true, required: false
  private _cname?: string[]; 
  public get cname() {
    return cdktf.Fn.tolist(this.getListAttribute('cname'));
  }
  public set cname(value: string[]) {
    this._cname = value;
  }
  public resetCname() {
    this._cname = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get cnameInput() {
    return this._cname;
  }

  // dnskey - computed: true, optional: true, required: false
  private _dnskey?: string[]; 
  public get dnskey() {
    return cdktf.Fn.tolist(this.getListAttribute('dnskey'));
  }
  public set dnskey(value: string[]) {
    this._dnskey = value;
  }
  public resetDnskey() {
    this._dnskey = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get dnskeyInput() {
    return this._dnskey;
  }

  // ds - computed: true, optional: true, required: false
  private _ds?: string[]; 
  public get ds() {
    return cdktf.Fn.tolist(this.getListAttribute('ds'));
  }
  public set ds(value: string[]) {
    this._ds = value;
  }
  public resetDs() {
    this._ds = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get dsInput() {
    return this._ds;
  }

  // mx - computed: true, optional: true, required: false
  private _mx?: string[]; 
  public get mx() {
    return cdktf.Fn.tolist(this.getListAttribute('mx'));
  }
  public set mx(value: string[]) {
    this._mx = value;
  }
  public resetMx() {
    this._mx = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get mxInput() {
    return this._mx;
  }

  // ns - computed: true, optional: true, required: false
  private _ns?: string[]; 
  public get ns() {
    return cdktf.Fn.tolist(this.getListAttribute('ns'));
  }
  public set ns(value: string[]) {
    this._ns = value;
  }
  public resetNs() {
    this._ns = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get nsInput() {
    return this._ns;
  }

  // nsec - computed: true, optional: true, required: false
  private _nsec?: string[]; 
  public get nsec() {
    return cdktf.Fn.tolist(this.getListAttribute('nsec'));
  }
  public set nsec(value: string[]) {
    this._nsec = value;
  }
  public resetNsec() {
    this._nsec = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get nsecInput() {
    return this._nsec;
  }

  // nsec3 - computed: true, optional: true, required: false
  private _nsec3?: string[]; 
  public get nsec3() {
    return cdktf.Fn.tolist(this.getListAttribute('nsec3'));
  }
  public set nsec3(value: string[]) {
    this._nsec3 = value;
  }
  public resetNsec3() {
    this._nsec3 = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get nsec3Input() {
    return this._nsec3;
  }

  // ptr - computed: true, optional: true, required: false
  private _ptr?: string[]; 
  public get ptr() {
    return cdktf.Fn.tolist(this.getListAttribute('ptr'));
  }
  public set ptr(value: string[]) {
    this._ptr = value;
  }
  public resetPtr() {
    this._ptr = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get ptrInput() {
    return this._ptr;
  }

  // soa - computed: true, optional: true, required: false
  private _soa?: string[]; 
  public get soa() {
    return cdktf.Fn.tolist(this.getListAttribute('soa'));
  }
  public set soa(value: string[]) {
    this._soa = value;
  }
  public resetSoa() {
    this._soa = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get soaInput() {
    return this._soa;
  }

  // spf - computed: true, optional: true, required: false
  private _spf?: string[]; 
  public get spf() {
    return cdktf.Fn.tolist(this.getListAttribute('spf'));
  }
  public set spf(value: string[]) {
    this._spf = value;
  }
  public resetSpf() {
    this._spf = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get spfInput() {
    return this._spf;
  }

  // srv - computed: true, optional: true, required: false
  private _srv?: string[]; 
  public get srv() {
    return cdktf.Fn.tolist(this.getListAttribute('srv'));
  }
  public set srv(value: string[]) {
    this._srv = value;
  }
  public resetSrv() {
    this._srv = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get srvInput() {
    return this._srv;
  }

  // txt - computed: true, optional: true, required: false
  private _txt?: string[]; 
  public get txt() {
    return cdktf.Fn.tolist(this.getListAttribute('txt'));
  }
  public set txt(value: string[]) {
    this._txt = value;
  }
  public resetTxt() {
    this._txt = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get txtInput() {
    return this._txt;
  }
}
export interface MonitorConfigUdp {
  /**
  * Packet loss threshold percentage.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#packet_loss_threshold Monitor#packet_loss_threshold}
  */
  readonly packetLossThreshold?: number;
  /**
  * Optional UDP payload to send, up to 1000 characters. A value that starts with `0x` followed by an even number of hex digits (case-insensitive) is sent as raw bytes; for example, `0x33444333` sends the bytes `33 44 43 33`. Any other value, including `0x` with odd-length or non-hex digits, is sent as text.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#payload Monitor#payload}
  */
  readonly payload?: string;
}

export function monitorConfigUdpToTerraform(struct?: MonitorConfigUdp | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    packet_loss_threshold: cdktf.numberToTerraform(struct!.packetLossThreshold),
    payload: cdktf.stringToTerraform(struct!.payload),
  }
}


export function monitorConfigUdpToHclTerraform(struct?: MonitorConfigUdp | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    packet_loss_threshold: {
      value: cdktf.numberToHclTerraform(struct!.packetLossThreshold),
      isBlock: false,
      type: "simple",
      storageClassType: "number",
    },
    payload: {
      value: cdktf.stringToHclTerraform(struct!.payload),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class MonitorConfigUdpOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): MonitorConfigUdp | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._packetLossThreshold !== undefined) {
      hasAnyValues = true;
      internalValueResult.packetLossThreshold = this._packetLossThreshold;
    }
    if (this._payload !== undefined) {
      hasAnyValues = true;
      internalValueResult.payload = this._payload;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: MonitorConfigUdp | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._packetLossThreshold = undefined;
      this._payload = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._packetLossThreshold = value.packetLossThreshold;
      this._payload = value.payload;
    }
  }

  // packet_loss_threshold - computed: true, optional: true, required: false
  private _packetLossThreshold?: number; 
  public get packetLossThreshold() {
    return this.getNumberAttribute('packet_loss_threshold');
  }
  public set packetLossThreshold(value: number) {
    this._packetLossThreshold = value;
  }
  public resetPacketLossThreshold() {
    this._packetLossThreshold = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get packetLossThresholdInput() {
    return this._packetLossThreshold;
  }

  // payload - computed: true, optional: true, required: false
  private _payload?: string; 
  public get payload() {
    return this.getStringAttribute('payload');
  }
  public set payload(value: string) {
    this._payload = value;
  }
  public resetPayload() {
    this._payload = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get payloadInput() {
    return this._payload;
  }
}
export interface MonitorConfigA {
  /**
  * API monitor assertion rules. Supported only for type=API. API Internal assigns assertion semantics; the provider never stores internal semantics metadata.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#api_assertions Monitor#api_assertions}
  */
  readonly apiAssertions?: MonitorConfigApiAssertions;
  /**
  * Number of additional retries before declaring an application or content failure (response status, body assertion, keyword, etc.) for `HTTP`, `KEYWORD`, and `API` monitors. Connection errors (DNS, TCP, TLS, timeouts) are unaffected and always retry.
  * 
  * - Allowed range: `0..3`.
  * - Omit the attribute → **preserve** the remote value.
  * - Set to `null` → **clear** the override; the API applies its own default.
  * 
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#application_error_retries Monitor#application_error_retries}
  */
  readonly applicationErrorRetries?: number;
  /**
  * DNS record lists for DNS monitors. If present on non-DNS types, validation fails.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#dns_records Monitor#dns_records}
  */
  readonly dnsRecords?: MonitorConfigDnsRecords;
  /**
  * IP family selection for HTTP/KEYWORD/PING/PORT/API/UDP monitors. Use ipv4Only or ipv6Only. Set empty string to clear and fall back to API default behavior.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#ip_version Monitor#ip_version}
  */
  readonly ipVersion?: string;
  /**
  * Reminder days before SSL expiry (0..365). Max 10 items.
  * 
  * - Omit the attribute → **preserve** remote values.
  * - Empty set `[]` → **clear** values on server.
  * Supported when `type = "HTTP"`, `"KEYWORD"`, or `"API"`.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#ssl_expiration_period_days Monitor#ssl_expiration_period_days}
  */
  readonly sslExpirationPeriodDays?: number[];
  /**
  * UDP monitor configuration. Supported only for type=UDP.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#udp Monitor#udp}
  */
  readonly udp?: MonitorConfigUdp;
}

export function monitorConfigAToTerraform(struct?: MonitorConfigA | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    api_assertions: monitorConfigApiAssertionsToTerraform(struct!.apiAssertions),
    application_error_retries: cdktf.numberToTerraform(struct!.applicationErrorRetries),
    dns_records: monitorConfigDnsRecordsToTerraform(struct!.dnsRecords),
    ip_version: cdktf.stringToTerraform(struct!.ipVersion),
    ssl_expiration_period_days: cdktf.listMapper(cdktf.numberToTerraform, false)(struct!.sslExpirationPeriodDays),
    udp: monitorConfigUdpToTerraform(struct!.udp),
  }
}


export function monitorConfigAToHclTerraform(struct?: MonitorConfigA | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    api_assertions: {
      value: monitorConfigApiAssertionsToHclTerraform(struct!.apiAssertions),
      isBlock: true,
      type: "struct",
      storageClassType: "MonitorConfigApiAssertions",
    },
    application_error_retries: {
      value: cdktf.numberToHclTerraform(struct!.applicationErrorRetries),
      isBlock: false,
      type: "simple",
      storageClassType: "number",
    },
    dns_records: {
      value: monitorConfigDnsRecordsToHclTerraform(struct!.dnsRecords),
      isBlock: true,
      type: "struct",
      storageClassType: "MonitorConfigDnsRecords",
    },
    ip_version: {
      value: cdktf.stringToHclTerraform(struct!.ipVersion),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    ssl_expiration_period_days: {
      value: cdktf.listMapperHcl(cdktf.numberToHclTerraform, false)(struct!.sslExpirationPeriodDays),
      isBlock: false,
      type: "set",
      storageClassType: "numberList",
    },
    udp: {
      value: monitorConfigUdpToHclTerraform(struct!.udp),
      isBlock: true,
      type: "struct",
      storageClassType: "MonitorConfigUdp",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class MonitorConfigAOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): MonitorConfigA | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._apiAssertions?.internalValue !== undefined) {
      hasAnyValues = true;
      internalValueResult.apiAssertions = this._apiAssertions?.internalValue;
    }
    if (this._applicationErrorRetries !== undefined) {
      hasAnyValues = true;
      internalValueResult.applicationErrorRetries = this._applicationErrorRetries;
    }
    if (this._dnsRecords?.internalValue !== undefined) {
      hasAnyValues = true;
      internalValueResult.dnsRecords = this._dnsRecords?.internalValue;
    }
    if (this._ipVersion !== undefined) {
      hasAnyValues = true;
      internalValueResult.ipVersion = this._ipVersion;
    }
    if (this._sslExpirationPeriodDays !== undefined) {
      hasAnyValues = true;
      internalValueResult.sslExpirationPeriodDays = this._sslExpirationPeriodDays;
    }
    if (this._udp?.internalValue !== undefined) {
      hasAnyValues = true;
      internalValueResult.udp = this._udp?.internalValue;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: MonitorConfigA | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._apiAssertions.internalValue = undefined;
      this._applicationErrorRetries = undefined;
      this._dnsRecords.internalValue = undefined;
      this._ipVersion = undefined;
      this._sslExpirationPeriodDays = undefined;
      this._udp.internalValue = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._apiAssertions.internalValue = value.apiAssertions;
      this._applicationErrorRetries = value.applicationErrorRetries;
      this._dnsRecords.internalValue = value.dnsRecords;
      this._ipVersion = value.ipVersion;
      this._sslExpirationPeriodDays = value.sslExpirationPeriodDays;
      this._udp.internalValue = value.udp;
    }
  }

  // api_assertions - computed: true, optional: true, required: false
  private _apiAssertions = new MonitorConfigApiAssertionsOutputReference(this, "api_assertions");
  public get apiAssertions() {
    return this._apiAssertions;
  }
  public putApiAssertions(value: MonitorConfigApiAssertions) {
    this._apiAssertions.internalValue = value;
  }
  public resetApiAssertions() {
    this._apiAssertions.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get apiAssertionsInput() {
    return this._apiAssertions.internalValue;
  }

  // application_error_retries - computed: true, optional: true, required: false
  private _applicationErrorRetries?: number; 
  public get applicationErrorRetries() {
    return this.getNumberAttribute('application_error_retries');
  }
  public set applicationErrorRetries(value: number) {
    this._applicationErrorRetries = value;
  }
  public resetApplicationErrorRetries() {
    this._applicationErrorRetries = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get applicationErrorRetriesInput() {
    return this._applicationErrorRetries;
  }

  // dns_records - computed: true, optional: true, required: false
  private _dnsRecords = new MonitorConfigDnsRecordsOutputReference(this, "dns_records");
  public get dnsRecords() {
    return this._dnsRecords;
  }
  public putDnsRecords(value: MonitorConfigDnsRecords) {
    this._dnsRecords.internalValue = value;
  }
  public resetDnsRecords() {
    this._dnsRecords.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get dnsRecordsInput() {
    return this._dnsRecords.internalValue;
  }

  // ip_version - computed: true, optional: true, required: false
  private _ipVersion?: string; 
  public get ipVersion() {
    return this.getStringAttribute('ip_version');
  }
  public set ipVersion(value: string) {
    this._ipVersion = value;
  }
  public resetIpVersion() {
    this._ipVersion = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get ipVersionInput() {
    return this._ipVersion;
  }

  // ssl_expiration_period_days - computed: true, optional: true, required: false
  private _sslExpirationPeriodDays?: number[]; 
  public get sslExpirationPeriodDays() {
    return cdktf.Token.asNumberList(cdktf.Fn.tolist(this.getNumberListAttribute('ssl_expiration_period_days')));
  }
  public set sslExpirationPeriodDays(value: number[]) {
    this._sslExpirationPeriodDays = value;
  }
  public resetSslExpirationPeriodDays() {
    this._sslExpirationPeriodDays = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get sslExpirationPeriodDaysInput() {
    return this._sslExpirationPeriodDays;
  }

  // udp - computed: true, optional: true, required: false
  private _udp = new MonitorConfigUdpOutputReference(this, "udp");
  public get udp() {
    return this._udp;
  }
  public putUdp(value: MonitorConfigUdp) {
    this._udp.internalValue = value;
  }
  public resetUdp() {
    this._udp.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get udpInput() {
    return this._udp.internalValue;
  }
}
export interface MonitorRegionData {
  /**
  * When true, UptimeRobot automatically chooses the monitoring region. Regions can be omitted in this mode. When omitted or false, configured regions are used as manually selected regions.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#auto_select Monitor#auto_select}
  */
  readonly autoSelect?: boolean | cdktf.IResolvable;
  /**
  * Active monitoring regions: na (North America), eu (Europe), as (Asia), oc (Oceania). Required unless auto_select is true.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#regions Monitor#regions}
  */
  readonly regions?: string[];
  /**
  * Optional per-region response-time thresholds in milliseconds. Keys must be exactly na, eu, as, or oc (lowercase, without whitespace) and must be selected regions.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#thresholds Monitor#thresholds}
  */
  readonly thresholds?: { [key: string]: number };
}

export function monitorRegionDataToTerraform(struct?: MonitorRegionData | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    auto_select: cdktf.booleanToTerraform(struct!.autoSelect),
    regions: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.regions),
    thresholds: cdktf.hashMapper(cdktf.numberToTerraform)(struct!.thresholds),
  }
}


export function monitorRegionDataToHclTerraform(struct?: MonitorRegionData | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    auto_select: {
      value: cdktf.booleanToHclTerraform(struct!.autoSelect),
      isBlock: false,
      type: "simple",
      storageClassType: "boolean",
    },
    regions: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.regions),
      isBlock: false,
      type: "set",
      storageClassType: "stringList",
    },
    thresholds: {
      value: cdktf.hashMapperHcl(cdktf.numberToHclTerraform)(struct!.thresholds),
      isBlock: false,
      type: "map",
      storageClassType: "numberMap",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class MonitorRegionDataOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): MonitorRegionData | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._autoSelect !== undefined) {
      hasAnyValues = true;
      internalValueResult.autoSelect = this._autoSelect;
    }
    if (this._regions !== undefined) {
      hasAnyValues = true;
      internalValueResult.regions = this._regions;
    }
    if (this._thresholds !== undefined) {
      hasAnyValues = true;
      internalValueResult.thresholds = this._thresholds;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: MonitorRegionData | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._autoSelect = undefined;
      this._regions = undefined;
      this._thresholds = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._autoSelect = value.autoSelect;
      this._regions = value.regions;
      this._thresholds = value.thresholds;
    }
  }

  // auto_select - computed: false, optional: true, required: false
  private _autoSelect?: boolean | cdktf.IResolvable; 
  public get autoSelect() {
    return this.getBooleanAttribute('auto_select');
  }
  public set autoSelect(value: boolean | cdktf.IResolvable) {
    this._autoSelect = value;
  }
  public resetAutoSelect() {
    this._autoSelect = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get autoSelectInput() {
    return this._autoSelect;
  }

  // regions - computed: false, optional: true, required: false
  private _regions?: string[]; 
  public get regions() {
    return cdktf.Fn.tolist(this.getListAttribute('regions'));
  }
  public set regions(value: string[]) {
    this._regions = value;
  }
  public resetRegions() {
    this._regions = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get regionsInput() {
    return this._regions;
  }

  // thresholds - computed: false, optional: true, required: false
  private _thresholds?: { [key: string]: number }; 
  public get thresholds() {
    return this.getNumberMapAttribute('thresholds');
  }
  public set thresholds(value: { [key: string]: number }) {
    this._thresholds = value;
  }
  public resetThresholds() {
    this._thresholds = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get thresholdsInput() {
    return this._thresholds;
  }
}

/**
* Represents a {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor uptimerobot_monitor}
*/
export class Monitor extends cdktf.TerraformResource {

  // =================
  // STATIC PROPERTIES
  // =================
  public static readonly tfResourceType = "uptimerobot_monitor";

  // ==============
  // STATIC Methods
  // ==============
  /**
  * Generates CDKTF code for importing a Monitor resource upon running "cdktf plan <stack-name>"
  * @param scope The scope in which to define this construct
  * @param importToId The construct id used in the generated config for the Monitor to import
  * @param importFromId The id of the existing Monitor that should be imported. Refer to the {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor#import import section} in the documentation of this resource for the id to use
  * @param provider? Optional instance of the provider where the Monitor to import is found
  */
  public static generateConfigForImport(scope: Construct, importToId: string, importFromId: string, provider?: cdktf.TerraformProvider) {
        return new cdktf.ImportableResource(scope, importToId, { terraformResourceType: "uptimerobot_monitor", importId: importFromId, provider });
      }

  // ===========
  // INITIALIZER
  // ===========

  /**
  * Create a new {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor uptimerobot_monitor} Resource
  *
  * @param scope The scope in which to define this construct
  * @param id The scoped construct ID. Must be unique amongst siblings in the same scope
  * @param options MonitorConfig
  */
  public constructor(scope: Construct, id: string, config: MonitorConfig) {
    super(scope, id, {
      terraformResourceType: 'uptimerobot_monitor',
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
    this._authType = config.authType;
    this._checkSslErrors = config.checkSslErrors;
    this._config.internalValue = config.config;
    this._customFields = config.customFields;
    this._customHttpHeaders = config.customHttpHeaders;
    this._domainExpirationReminder = config.domainExpirationReminder;
    this._followRedirections = config.followRedirections;
    this._gracePeriod = config.gracePeriod;
    this._groupId = config.groupId;
    this._httpMethodType = config.httpMethodType;
    this._httpPassword = config.httpPassword;
    this._httpUsername = config.httpUsername;
    this._interval = config.interval;
    this._isPaused = config.isPaused;
    this._keywordCaseType = config.keywordCaseType;
    this._keywordType = config.keywordType;
    this._keywordValue = config.keywordValue;
    this._maintenanceWindowIds = config.maintenanceWindowIds;
    this._name = config.name;
    this._port = config.port;
    this._portAlertCondition = config.portAlertCondition;
    this._postValueData = config.postValueData;
    this._postValueKv = config.postValueKv;
    this._regionData.internalValue = config.regionData;
    this._regionalData = config.regionalData;
    this._responseTimeThreshold = config.responseTimeThreshold;
    this._responseTimeThresholdMode = config.responseTimeThresholdMode;
    this._sslExpirationReminder = config.sslExpirationReminder;
    this._successHttpResponseCodes = config.successHttpResponseCodes;
    this._tags = config.tags;
    this._timeout = config.timeout;
    this._type = config.type;
    this._url = config.url;
  }

  // ==========
  // ATTRIBUTES
  // ==========

  // assigned_alert_contacts - computed: false, optional: true, required: false
  private _assignedAlertContacts = new MonitorAssignedAlertContactsList(this, "assigned_alert_contacts", true);
  public get assignedAlertContacts() {
    return this._assignedAlertContacts;
  }
  public putAssignedAlertContacts(value: MonitorAssignedAlertContacts[] | cdktf.IResolvable) {
    this._assignedAlertContacts.internalValue = value;
  }
  public resetAssignedAlertContacts() {
    this._assignedAlertContacts.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get assignedAlertContactsInput() {
    return this._assignedAlertContacts.internalValue;
  }

  // auth_type - computed: true, optional: true, required: false
  private _authType?: string; 
  public get authType() {
    return this.getStringAttribute('auth_type');
  }
  public set authType(value: string) {
    this._authType = value;
  }
  public resetAuthType() {
    this._authType = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get authTypeInput() {
    return this._authType;
  }

  // auto_thresholds - computed: true, optional: false, required: false
  private _autoThresholds = new MonitorAutoThresholdsMap(this, "auto_thresholds");
  public get autoThresholds() {
    return this._autoThresholds;
  }

  // check_ssl_errors - computed: true, optional: true, required: false
  private _checkSslErrors?: boolean | cdktf.IResolvable; 
  public get checkSslErrors() {
    return this.getBooleanAttribute('check_ssl_errors');
  }
  public set checkSslErrors(value: boolean | cdktf.IResolvable) {
    this._checkSslErrors = value;
  }
  public resetCheckSslErrors() {
    this._checkSslErrors = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get checkSslErrorsInput() {
    return this._checkSslErrors;
  }

  // config - computed: true, optional: true, required: false
  private _config = new MonitorConfigAOutputReference(this, "config");
  public get config() {
    return this._config;
  }
  public putConfig(value: MonitorConfigA) {
    this._config.internalValue = value;
  }
  public resetConfig() {
    this._config.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get configInput() {
    return this._config.internalValue;
  }

  // custom_fields - computed: false, optional: true, required: false
  private _customFields?: { [key: string]: string }; 
  public get customFields() {
    return this.getStringMapAttribute('custom_fields');
  }
  public set customFields(value: { [key: string]: string }) {
    this._customFields = value;
  }
  public resetCustomFields() {
    this._customFields = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get customFieldsInput() {
    return this._customFields;
  }

  // custom_http_headers - computed: false, optional: true, required: false
  private _customHttpHeaders?: { [key: string]: string }; 
  public get customHttpHeaders() {
    return this.getStringMapAttribute('custom_http_headers');
  }
  public set customHttpHeaders(value: { [key: string]: string }) {
    this._customHttpHeaders = value;
  }
  public resetCustomHttpHeaders() {
    this._customHttpHeaders = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get customHttpHeadersInput() {
    return this._customHttpHeaders;
  }

  // domain_expiration_reminder - computed: true, optional: true, required: false
  private _domainExpirationReminder?: boolean | cdktf.IResolvable; 
  public get domainExpirationReminder() {
    return this.getBooleanAttribute('domain_expiration_reminder');
  }
  public set domainExpirationReminder(value: boolean | cdktf.IResolvable) {
    this._domainExpirationReminder = value;
  }
  public resetDomainExpirationReminder() {
    this._domainExpirationReminder = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get domainExpirationReminderInput() {
    return this._domainExpirationReminder;
  }

  // follow_redirections - computed: true, optional: true, required: false
  private _followRedirections?: boolean | cdktf.IResolvable; 
  public get followRedirections() {
    return this.getBooleanAttribute('follow_redirections');
  }
  public set followRedirections(value: boolean | cdktf.IResolvable) {
    this._followRedirections = value;
  }
  public resetFollowRedirections() {
    this._followRedirections = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get followRedirectionsInput() {
    return this._followRedirections;
  }

  // grace_period - computed: false, optional: true, required: false
  private _gracePeriod?: number; 
  public get gracePeriod() {
    return this.getNumberAttribute('grace_period');
  }
  public set gracePeriod(value: number) {
    this._gracePeriod = value;
  }
  public resetGracePeriod() {
    this._gracePeriod = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get gracePeriodInput() {
    return this._gracePeriod;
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

  // http_method_type - computed: true, optional: true, required: false
  private _httpMethodType?: string; 
  public get httpMethodType() {
    return this.getStringAttribute('http_method_type');
  }
  public set httpMethodType(value: string) {
    this._httpMethodType = value;
  }
  public resetHttpMethodType() {
    this._httpMethodType = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get httpMethodTypeInput() {
    return this._httpMethodType;
  }

  // http_password - computed: true, optional: true, required: false
  private _httpPassword?: string; 
  public get httpPassword() {
    return this.getStringAttribute('http_password');
  }
  public set httpPassword(value: string) {
    this._httpPassword = value;
  }
  public resetHttpPassword() {
    this._httpPassword = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get httpPasswordInput() {
    return this._httpPassword;
  }

  // http_username - computed: true, optional: true, required: false
  private _httpUsername?: string; 
  public get httpUsername() {
    return this.getStringAttribute('http_username');
  }
  public set httpUsername(value: string) {
    this._httpUsername = value;
  }
  public resetHttpUsername() {
    this._httpUsername = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get httpUsernameInput() {
    return this._httpUsername;
  }

  // id - computed: true, optional: false, required: false
  public get id() {
    return this.getStringAttribute('id');
  }

  // interval - computed: false, optional: false, required: true
  private _interval?: number; 
  public get interval() {
    return this.getNumberAttribute('interval');
  }
  public set interval(value: number) {
    this._interval = value;
  }
  // Temporarily expose input value. Use with caution.
  public get intervalInput() {
    return this._interval;
  }

  // is_paused - computed: false, optional: true, required: false
  private _isPaused?: boolean | cdktf.IResolvable; 
  public get isPaused() {
    return this.getBooleanAttribute('is_paused');
  }
  public set isPaused(value: boolean | cdktf.IResolvable) {
    this._isPaused = value;
  }
  public resetIsPaused() {
    this._isPaused = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get isPausedInput() {
    return this._isPaused;
  }

  // keyword_case_type - computed: false, optional: true, required: false
  private _keywordCaseType?: string; 
  public get keywordCaseType() {
    return this.getStringAttribute('keyword_case_type');
  }
  public set keywordCaseType(value: string) {
    this._keywordCaseType = value;
  }
  public resetKeywordCaseType() {
    this._keywordCaseType = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get keywordCaseTypeInput() {
    return this._keywordCaseType;
  }

  // keyword_type - computed: false, optional: true, required: false
  private _keywordType?: string; 
  public get keywordType() {
    return this.getStringAttribute('keyword_type');
  }
  public set keywordType(value: string) {
    this._keywordType = value;
  }
  public resetKeywordType() {
    this._keywordType = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get keywordTypeInput() {
    return this._keywordType;
  }

  // keyword_value - computed: false, optional: true, required: false
  private _keywordValue?: string; 
  public get keywordValue() {
    return this.getStringAttribute('keyword_value');
  }
  public set keywordValue(value: string) {
    this._keywordValue = value;
  }
  public resetKeywordValue() {
    this._keywordValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get keywordValueInput() {
    return this._keywordValue;
  }

  // maintenance_window_ids - computed: false, optional: true, required: false
  private _maintenanceWindowIds?: number[]; 
  public get maintenanceWindowIds() {
    return cdktf.Token.asNumberList(cdktf.Fn.tolist(this.getNumberListAttribute('maintenance_window_ids')));
  }
  public set maintenanceWindowIds(value: number[]) {
    this._maintenanceWindowIds = value;
  }
  public resetMaintenanceWindowIds() {
    this._maintenanceWindowIds = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get maintenanceWindowIdsInput() {
    return this._maintenanceWindowIds;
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

  // port - computed: false, optional: true, required: false
  private _port?: number; 
  public get port() {
    return this.getNumberAttribute('port');
  }
  public set port(value: number) {
    this._port = value;
  }
  public resetPort() {
    this._port = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get portInput() {
    return this._port;
  }

  // port_alert_condition - computed: true, optional: true, required: false
  private _portAlertCondition?: string; 
  public get portAlertCondition() {
    return this.getStringAttribute('port_alert_condition');
  }
  public set portAlertCondition(value: string) {
    this._portAlertCondition = value;
  }
  public resetPortAlertCondition() {
    this._portAlertCondition = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get portAlertConditionInput() {
    return this._portAlertCondition;
  }

  // post_value_data - computed: false, optional: true, required: false
  private _postValueData?: string; 
  public get postValueData() {
    return this.getStringAttribute('post_value_data');
  }
  public set postValueData(value: string) {
    this._postValueData = value;
  }
  public resetPostValueData() {
    this._postValueData = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get postValueDataInput() {
    return this._postValueData;
  }

  // post_value_kv - computed: false, optional: true, required: false
  private _postValueKv?: { [key: string]: string }; 
  public get postValueKv() {
    return this.getStringMapAttribute('post_value_kv');
  }
  public set postValueKv(value: { [key: string]: string }) {
    this._postValueKv = value;
  }
  public resetPostValueKv() {
    this._postValueKv = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get postValueKvInput() {
    return this._postValueKv;
  }

  // post_value_type - computed: true, optional: false, required: false
  public get postValueType() {
    return this.getStringAttribute('post_value_type');
  }

  // region_data - computed: false, optional: true, required: false
  private _regionData = new MonitorRegionDataOutputReference(this, "region_data");
  public get regionData() {
    return this._regionData;
  }
  public putRegionData(value: MonitorRegionData) {
    this._regionData.internalValue = value;
  }
  public resetRegionData() {
    this._regionData.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get regionDataInput() {
    return this._regionData.internalValue;
  }

  // regional_data - computed: false, optional: true, required: false
  private _regionalData?: string; 
  public get regionalData() {
    return this.getStringAttribute('regional_data');
  }
  public set regionalData(value: string) {
    this._regionalData = value;
  }
  public resetRegionalData() {
    this._regionalData = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get regionalDataInput() {
    return this._regionalData;
  }

  // response_time_threshold - computed: false, optional: true, required: false
  private _responseTimeThreshold?: number; 
  public get responseTimeThreshold() {
    return this.getNumberAttribute('response_time_threshold');
  }
  public set responseTimeThreshold(value: number) {
    this._responseTimeThreshold = value;
  }
  public resetResponseTimeThreshold() {
    this._responseTimeThreshold = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get responseTimeThresholdInput() {
    return this._responseTimeThreshold;
  }

  // response_time_threshold_mode - computed: true, optional: true, required: false
  private _responseTimeThresholdMode?: string; 
  public get responseTimeThresholdMode() {
    return this.getStringAttribute('response_time_threshold_mode');
  }
  public set responseTimeThresholdMode(value: string) {
    this._responseTimeThresholdMode = value;
  }
  public resetResponseTimeThresholdMode() {
    this._responseTimeThresholdMode = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get responseTimeThresholdModeInput() {
    return this._responseTimeThresholdMode;
  }

  // ssl_expiration_reminder - computed: true, optional: true, required: false
  private _sslExpirationReminder?: boolean | cdktf.IResolvable; 
  public get sslExpirationReminder() {
    return this.getBooleanAttribute('ssl_expiration_reminder');
  }
  public set sslExpirationReminder(value: boolean | cdktf.IResolvable) {
    this._sslExpirationReminder = value;
  }
  public resetSslExpirationReminder() {
    this._sslExpirationReminder = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get sslExpirationReminderInput() {
    return this._sslExpirationReminder;
  }

  // status - computed: true, optional: false, required: false
  public get status() {
    return this.getStringAttribute('status');
  }

  // success_http_response_codes - computed: true, optional: true, required: false
  private _successHttpResponseCodes?: string[]; 
  public get successHttpResponseCodes() {
    return cdktf.Fn.tolist(this.getListAttribute('success_http_response_codes'));
  }
  public set successHttpResponseCodes(value: string[]) {
    this._successHttpResponseCodes = value;
  }
  public resetSuccessHttpResponseCodes() {
    this._successHttpResponseCodes = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get successHttpResponseCodesInput() {
    return this._successHttpResponseCodes;
  }

  // tags - computed: true, optional: true, required: false
  private _tags?: string[]; 
  public get tags() {
    return cdktf.Fn.tolist(this.getListAttribute('tags'));
  }
  public set tags(value: string[]) {
    this._tags = value;
  }
  public resetTags() {
    this._tags = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get tagsInput() {
    return this._tags;
  }

  // timeout - computed: true, optional: true, required: false
  private _timeout?: number; 
  public get timeout() {
    return this.getNumberAttribute('timeout');
  }
  public set timeout(value: number) {
    this._timeout = value;
  }
  public resetTimeout() {
    this._timeout = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get timeoutInput() {
    return this._timeout;
  }

  // type - computed: false, optional: false, required: true
  private _type?: string; 
  public get type() {
    return this.getStringAttribute('type');
  }
  public set type(value: string) {
    this._type = value;
  }
  // Temporarily expose input value. Use with caution.
  public get typeInput() {
    return this._type;
  }

  // url - computed: true, optional: true, required: false
  private _url?: string; 
  public get url() {
    return this.getStringAttribute('url');
  }
  public set url(value: string) {
    this._url = value;
  }
  public resetUrl() {
    this._url = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get urlInput() {
    return this._url;
  }

  // =========
  // SYNTHESIS
  // =========

  protected synthesizeAttributes(): { [name: string]: any } {
    return {
      assigned_alert_contacts: cdktf.listMapper(monitorAssignedAlertContactsToTerraform, false)(this._assignedAlertContacts.internalValue),
      auth_type: cdktf.stringToTerraform(this._authType),
      check_ssl_errors: cdktf.booleanToTerraform(this._checkSslErrors),
      config: monitorConfigAToTerraform(this._config.internalValue),
      custom_fields: cdktf.hashMapper(cdktf.stringToTerraform)(this._customFields),
      custom_http_headers: cdktf.hashMapper(cdktf.stringToTerraform)(this._customHttpHeaders),
      domain_expiration_reminder: cdktf.booleanToTerraform(this._domainExpirationReminder),
      follow_redirections: cdktf.booleanToTerraform(this._followRedirections),
      grace_period: cdktf.numberToTerraform(this._gracePeriod),
      group_id: cdktf.numberToTerraform(this._groupId),
      http_method_type: cdktf.stringToTerraform(this._httpMethodType),
      http_password: cdktf.stringToTerraform(this._httpPassword),
      http_username: cdktf.stringToTerraform(this._httpUsername),
      interval: cdktf.numberToTerraform(this._interval),
      is_paused: cdktf.booleanToTerraform(this._isPaused),
      keyword_case_type: cdktf.stringToTerraform(this._keywordCaseType),
      keyword_type: cdktf.stringToTerraform(this._keywordType),
      keyword_value: cdktf.stringToTerraform(this._keywordValue),
      maintenance_window_ids: cdktf.listMapper(cdktf.numberToTerraform, false)(this._maintenanceWindowIds),
      name: cdktf.stringToTerraform(this._name),
      port: cdktf.numberToTerraform(this._port),
      port_alert_condition: cdktf.stringToTerraform(this._portAlertCondition),
      post_value_data: cdktf.stringToTerraform(this._postValueData),
      post_value_kv: cdktf.hashMapper(cdktf.stringToTerraform)(this._postValueKv),
      region_data: monitorRegionDataToTerraform(this._regionData.internalValue),
      regional_data: cdktf.stringToTerraform(this._regionalData),
      response_time_threshold: cdktf.numberToTerraform(this._responseTimeThreshold),
      response_time_threshold_mode: cdktf.stringToTerraform(this._responseTimeThresholdMode),
      ssl_expiration_reminder: cdktf.booleanToTerraform(this._sslExpirationReminder),
      success_http_response_codes: cdktf.listMapper(cdktf.stringToTerraform, false)(this._successHttpResponseCodes),
      tags: cdktf.listMapper(cdktf.stringToTerraform, false)(this._tags),
      timeout: cdktf.numberToTerraform(this._timeout),
      type: cdktf.stringToTerraform(this._type),
      url: cdktf.stringToTerraform(this._url),
    };
  }

  protected synthesizeHclAttributes(): { [name: string]: any } {
    const attrs = {
      assigned_alert_contacts: {
        value: cdktf.listMapperHcl(monitorAssignedAlertContactsToHclTerraform, false)(this._assignedAlertContacts.internalValue),
        isBlock: true,
        type: "set",
        storageClassType: "MonitorAssignedAlertContactsList",
      },
      auth_type: {
        value: cdktf.stringToHclTerraform(this._authType),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      check_ssl_errors: {
        value: cdktf.booleanToHclTerraform(this._checkSslErrors),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      config: {
        value: monitorConfigAToHclTerraform(this._config.internalValue),
        isBlock: true,
        type: "struct",
        storageClassType: "MonitorConfigA",
      },
      custom_fields: {
        value: cdktf.hashMapperHcl(cdktf.stringToHclTerraform)(this._customFields),
        isBlock: false,
        type: "map",
        storageClassType: "stringMap",
      },
      custom_http_headers: {
        value: cdktf.hashMapperHcl(cdktf.stringToHclTerraform)(this._customHttpHeaders),
        isBlock: false,
        type: "map",
        storageClassType: "stringMap",
      },
      domain_expiration_reminder: {
        value: cdktf.booleanToHclTerraform(this._domainExpirationReminder),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      follow_redirections: {
        value: cdktf.booleanToHclTerraform(this._followRedirections),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      grace_period: {
        value: cdktf.numberToHclTerraform(this._gracePeriod),
        isBlock: false,
        type: "simple",
        storageClassType: "number",
      },
      group_id: {
        value: cdktf.numberToHclTerraform(this._groupId),
        isBlock: false,
        type: "simple",
        storageClassType: "number",
      },
      http_method_type: {
        value: cdktf.stringToHclTerraform(this._httpMethodType),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      http_password: {
        value: cdktf.stringToHclTerraform(this._httpPassword),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      http_username: {
        value: cdktf.stringToHclTerraform(this._httpUsername),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      interval: {
        value: cdktf.numberToHclTerraform(this._interval),
        isBlock: false,
        type: "simple",
        storageClassType: "number",
      },
      is_paused: {
        value: cdktf.booleanToHclTerraform(this._isPaused),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      keyword_case_type: {
        value: cdktf.stringToHclTerraform(this._keywordCaseType),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      keyword_type: {
        value: cdktf.stringToHclTerraform(this._keywordType),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      keyword_value: {
        value: cdktf.stringToHclTerraform(this._keywordValue),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      maintenance_window_ids: {
        value: cdktf.listMapperHcl(cdktf.numberToHclTerraform, false)(this._maintenanceWindowIds),
        isBlock: false,
        type: "set",
        storageClassType: "numberList",
      },
      name: {
        value: cdktf.stringToHclTerraform(this._name),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      port: {
        value: cdktf.numberToHclTerraform(this._port),
        isBlock: false,
        type: "simple",
        storageClassType: "number",
      },
      port_alert_condition: {
        value: cdktf.stringToHclTerraform(this._portAlertCondition),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      post_value_data: {
        value: cdktf.stringToHclTerraform(this._postValueData),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      post_value_kv: {
        value: cdktf.hashMapperHcl(cdktf.stringToHclTerraform)(this._postValueKv),
        isBlock: false,
        type: "map",
        storageClassType: "stringMap",
      },
      region_data: {
        value: monitorRegionDataToHclTerraform(this._regionData.internalValue),
        isBlock: true,
        type: "struct",
        storageClassType: "MonitorRegionData",
      },
      regional_data: {
        value: cdktf.stringToHclTerraform(this._regionalData),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      response_time_threshold: {
        value: cdktf.numberToHclTerraform(this._responseTimeThreshold),
        isBlock: false,
        type: "simple",
        storageClassType: "number",
      },
      response_time_threshold_mode: {
        value: cdktf.stringToHclTerraform(this._responseTimeThresholdMode),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      ssl_expiration_reminder: {
        value: cdktf.booleanToHclTerraform(this._sslExpirationReminder),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      success_http_response_codes: {
        value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(this._successHttpResponseCodes),
        isBlock: false,
        type: "set",
        storageClassType: "stringList",
      },
      tags: {
        value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(this._tags),
        isBlock: false,
        type: "set",
        storageClassType: "stringList",
      },
      timeout: {
        value: cdktf.numberToHclTerraform(this._timeout),
        isBlock: false,
        type: "simple",
        storageClassType: "number",
      },
      type: {
        value: cdktf.stringToHclTerraform(this._type),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      url: {
        value: cdktf.stringToHclTerraform(this._url),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
    };

    // remove undefined attributes
    return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined ))
  }
}
