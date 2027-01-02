// https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/integration
// generated from terraform resource schema

import { Construct } from 'constructs';
import * as cdktf from 'cdktf';

// Configuration

export interface IntegrationConfig extends cdktf.TerraformMetaArguments {
  /**
  * PagerDuty: auto-resolve incidents after up event.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/integration#auto_resolve Integration#auto_resolve}
  */
  readonly autoResolve?: boolean | cdktf.IResolvable;
  /**
  * Custom HTTP headers to send with webhook notifications. Only valid for webhook integrations. Set `{}` to clear managed custom headers.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/integration#custom_headers Integration#custom_headers}
  */
  readonly customHeaders?: { [key: string]: string };
  /**
  * The custom value for the integration. Only valid for slack (#channel), telegram (chat_id), and pushover (device name). Not used for webhook integrations (webhook settings are stored in dedicated fields).
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/integration#custom_value Integration#custom_value}
  */
  readonly customValue?: string;
  /**
  * Enable notifications for specific events (1 for up and down, 2 for down only, 3 for up only, 4 for none).
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/integration#enable_notifications_for Integration#enable_notifications_for}
  */
  readonly enableNotificationsFor: number;
  /**
  * PagerDuty service region. One of: `us`, `eu`.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/integration#location Integration#location}
  */
  readonly location?: string;
  /**
  * The name of the integration.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/integration#name Integration#name}
  */
  readonly name: string;
  /**
  * The POST value to send with the webhook. Only valid for webhook integrations.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/integration#post_value Integration#post_value}
  */
  readonly postValue?: string;
  /**
  * Pushover priority (Lowest, Low, Normal, High, Emergency).
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/integration#priority Integration#priority}
  */
  readonly priority?: string;
  /**
  * Whether to send the webhook payload as JSON. Only valid for webhook integrations.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/integration#send_as_json Integration#send_as_json}
  */
  readonly sendAsJson?: boolean | cdktf.IResolvable;
  /**
  * Whether to send the webhook payload as POST parameters. Only valid for webhook integrations. Set `false` to disable this option. Omit it or set it to `null` to leave it out of API requests.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/integration#send_as_post_parameters Integration#send_as_post_parameters}
  */
  readonly sendAsPostParameters?: boolean | cdktf.IResolvable;
  /**
  * Whether to send the webhook payload as query string. Only valid for webhook integrations. Set `false` to disable this option. Omit it or set it to `null` to leave it out of API requests.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/integration#send_as_query_string Integration#send_as_query_string}
  */
  readonly sendAsQueryString?: boolean | cdktf.IResolvable;
  /**
  * Whether to enable SSL expiration reminders.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/integration#ssl_expiration_reminder Integration#ssl_expiration_reminder}
  */
  readonly sslExpirationReminder: boolean | cdktf.IResolvable;
  /**
  * The type of the integration (slack, webhook, discord, telegram, pushover, pushbullet, msteams, zapier, pagerduty, googlechat, splunk, mattermost).
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/integration#type Integration#type}
  */
  readonly type: string;
  /**
  * The value for the integration (e.g. webhook URL).
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/integration#value Integration#value}
  */
  readonly value: string;
}

/**
* Represents a {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/integration uptimerobot_integration}
*/
export class Integration extends cdktf.TerraformResource {

  // =================
  // STATIC PROPERTIES
  // =================
  public static readonly tfResourceType = "uptimerobot_integration";

  // ==============
  // STATIC Methods
  // ==============
  /**
  * Generates CDKTF code for importing a Integration resource upon running "cdktf plan <stack-name>"
  * @param scope The scope in which to define this construct
  * @param importToId The construct id used in the generated config for the Integration to import
  * @param importFromId The id of the existing Integration that should be imported. Refer to the {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/integration#import import section} in the documentation of this resource for the id to use
  * @param provider? Optional instance of the provider where the Integration to import is found
  */
  public static generateConfigForImport(scope: Construct, importToId: string, importFromId: string, provider?: cdktf.TerraformProvider) {
        return new cdktf.ImportableResource(scope, importToId, { terraformResourceType: "uptimerobot_integration", importId: importFromId, provider });
      }

  // ===========
  // INITIALIZER
  // ===========

  /**
  * Create a new {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/integration uptimerobot_integration} Resource
  *
  * @param scope The scope in which to define this construct
  * @param id The scoped construct ID. Must be unique amongst siblings in the same scope
  * @param options IntegrationConfig
  */
  public constructor(scope: Construct, id: string, config: IntegrationConfig) {
    super(scope, id, {
      terraformResourceType: 'uptimerobot_integration',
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
    this._autoResolve = config.autoResolve;
    this._customHeaders = config.customHeaders;
    this._customValue = config.customValue;
    this._enableNotificationsFor = config.enableNotificationsFor;
    this._location = config.location;
    this._name = config.name;
    this._postValue = config.postValue;
    this._priority = config.priority;
    this._sendAsJson = config.sendAsJson;
    this._sendAsPostParameters = config.sendAsPostParameters;
    this._sendAsQueryString = config.sendAsQueryString;
    this._sslExpirationReminder = config.sslExpirationReminder;
    this._type = config.type;
    this._value = config.value;
  }

  // ==========
  // ATTRIBUTES
  // ==========

  // auto_resolve - computed: false, optional: true, required: false
  private _autoResolve?: boolean | cdktf.IResolvable; 
  public get autoResolve() {
    return this.getBooleanAttribute('auto_resolve');
  }
  public set autoResolve(value: boolean | cdktf.IResolvable) {
    this._autoResolve = value;
  }
  public resetAutoResolve() {
    this._autoResolve = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get autoResolveInput() {
    return this._autoResolve;
  }

  // custom_headers - computed: true, optional: true, required: false
  private _customHeaders?: { [key: string]: string }; 
  public get customHeaders() {
    return this.getStringMapAttribute('custom_headers');
  }
  public set customHeaders(value: { [key: string]: string }) {
    this._customHeaders = value;
  }
  public resetCustomHeaders() {
    this._customHeaders = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get customHeadersInput() {
    return this._customHeaders;
  }

  // custom_value - computed: false, optional: true, required: false
  private _customValue?: string; 
  public get customValue() {
    return this.getStringAttribute('custom_value');
  }
  public set customValue(value: string) {
    this._customValue = value;
  }
  public resetCustomValue() {
    this._customValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get customValueInput() {
    return this._customValue;
  }

  // enable_notifications_for - computed: false, optional: false, required: true
  private _enableNotificationsFor?: number; 
  public get enableNotificationsFor() {
    return this.getNumberAttribute('enable_notifications_for');
  }
  public set enableNotificationsFor(value: number) {
    this._enableNotificationsFor = value;
  }
  // Temporarily expose input value. Use with caution.
  public get enableNotificationsForInput() {
    return this._enableNotificationsFor;
  }

  // id - computed: true, optional: false, required: false
  public get id() {
    return this.getStringAttribute('id');
  }

  // location - computed: false, optional: true, required: false
  private _location?: string; 
  public get location() {
    return this.getStringAttribute('location');
  }
  public set location(value: string) {
    this._location = value;
  }
  public resetLocation() {
    this._location = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get locationInput() {
    return this._location;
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

  // post_value - computed: false, optional: true, required: false
  private _postValue?: string; 
  public get postValue() {
    return this.getStringAttribute('post_value');
  }
  public set postValue(value: string) {
    this._postValue = value;
  }
  public resetPostValue() {
    this._postValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get postValueInput() {
    return this._postValue;
  }

  // priority - computed: false, optional: true, required: false
  private _priority?: string; 
  public get priority() {
    return this.getStringAttribute('priority');
  }
  public set priority(value: string) {
    this._priority = value;
  }
  public resetPriority() {
    this._priority = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get priorityInput() {
    return this._priority;
  }

  // send_as_json - computed: false, optional: true, required: false
  private _sendAsJson?: boolean | cdktf.IResolvable; 
  public get sendAsJson() {
    return this.getBooleanAttribute('send_as_json');
  }
  public set sendAsJson(value: boolean | cdktf.IResolvable) {
    this._sendAsJson = value;
  }
  public resetSendAsJson() {
    this._sendAsJson = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get sendAsJsonInput() {
    return this._sendAsJson;
  }

  // send_as_post_parameters - computed: false, optional: true, required: false
  private _sendAsPostParameters?: boolean | cdktf.IResolvable; 
  public get sendAsPostParameters() {
    return this.getBooleanAttribute('send_as_post_parameters');
  }
  public set sendAsPostParameters(value: boolean | cdktf.IResolvable) {
    this._sendAsPostParameters = value;
  }
  public resetSendAsPostParameters() {
    this._sendAsPostParameters = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get sendAsPostParametersInput() {
    return this._sendAsPostParameters;
  }

  // send_as_query_string - computed: false, optional: true, required: false
  private _sendAsQueryString?: boolean | cdktf.IResolvable; 
  public get sendAsQueryString() {
    return this.getBooleanAttribute('send_as_query_string');
  }
  public set sendAsQueryString(value: boolean | cdktf.IResolvable) {
    this._sendAsQueryString = value;
  }
  public resetSendAsQueryString() {
    this._sendAsQueryString = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get sendAsQueryStringInput() {
    return this._sendAsQueryString;
  }

  // ssl_expiration_reminder - computed: false, optional: false, required: true
  private _sslExpirationReminder?: boolean | cdktf.IResolvable; 
  public get sslExpirationReminder() {
    return this.getBooleanAttribute('ssl_expiration_reminder');
  }
  public set sslExpirationReminder(value: boolean | cdktf.IResolvable) {
    this._sslExpirationReminder = value;
  }
  // Temporarily expose input value. Use with caution.
  public get sslExpirationReminderInput() {
    return this._sslExpirationReminder;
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

  // value - computed: false, optional: false, required: true
  private _value?: string; 
  public get value() {
    return this.getStringAttribute('value');
  }
  public set value(value: string) {
    this._value = value;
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
      auto_resolve: cdktf.booleanToTerraform(this._autoResolve),
      custom_headers: cdktf.hashMapper(cdktf.stringToTerraform)(this._customHeaders),
      custom_value: cdktf.stringToTerraform(this._customValue),
      enable_notifications_for: cdktf.numberToTerraform(this._enableNotificationsFor),
      location: cdktf.stringToTerraform(this._location),
      name: cdktf.stringToTerraform(this._name),
      post_value: cdktf.stringToTerraform(this._postValue),
      priority: cdktf.stringToTerraform(this._priority),
      send_as_json: cdktf.booleanToTerraform(this._sendAsJson),
      send_as_post_parameters: cdktf.booleanToTerraform(this._sendAsPostParameters),
      send_as_query_string: cdktf.booleanToTerraform(this._sendAsQueryString),
      ssl_expiration_reminder: cdktf.booleanToTerraform(this._sslExpirationReminder),
      type: cdktf.stringToTerraform(this._type),
      value: cdktf.stringToTerraform(this._value),
    };
  }

  protected synthesizeHclAttributes(): { [name: string]: any } {
    const attrs = {
      auto_resolve: {
        value: cdktf.booleanToHclTerraform(this._autoResolve),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      custom_headers: {
        value: cdktf.hashMapperHcl(cdktf.stringToHclTerraform)(this._customHeaders),
        isBlock: false,
        type: "map",
        storageClassType: "stringMap",
      },
      custom_value: {
        value: cdktf.stringToHclTerraform(this._customValue),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      enable_notifications_for: {
        value: cdktf.numberToHclTerraform(this._enableNotificationsFor),
        isBlock: false,
        type: "simple",
        storageClassType: "number",
      },
      location: {
        value: cdktf.stringToHclTerraform(this._location),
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
      post_value: {
        value: cdktf.stringToHclTerraform(this._postValue),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      priority: {
        value: cdktf.stringToHclTerraform(this._priority),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      send_as_json: {
        value: cdktf.booleanToHclTerraform(this._sendAsJson),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      send_as_post_parameters: {
        value: cdktf.booleanToHclTerraform(this._sendAsPostParameters),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      send_as_query_string: {
        value: cdktf.booleanToHclTerraform(this._sendAsQueryString),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      ssl_expiration_reminder: {
        value: cdktf.booleanToHclTerraform(this._sslExpirationReminder),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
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
