// https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/alert_contact
// generated from terraform resource schema

import { Construct } from 'constructs';
import * as cdktf from 'cdktf';

// Configuration

export interface AlertContactConfig extends cdktf.TerraformMetaArguments {
  /**
  * Android push channel used for down notifications. Only valid for `mobile_app_android` contacts.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/alert_contact#android_push_down_channel AlertContact#android_push_down_channel}
  */
  readonly androidPushDownChannel?: string;
  /**
  * Android push channel used for up notifications. Only valid for `mobile_app_android` contacts.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/alert_contact#android_push_up_channel AlertContact#android_push_up_channel}
  */
  readonly androidPushUpChannel?: string;
  /**
  * Device fingerprint. Required when creating `mobile_app_ios` or `mobile_app_android` contacts. The public API does not return this value after creation, so imported resources leave it unset.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/alert_contact#device_fingerprint AlertContact#device_fingerprint}
  */
  readonly deviceFingerprint?: string;
  /**
  * Whether the alert contact is active. Set to `false` to pause notifications for this contact without deleting it.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/alert_contact#is_active AlertContact#is_active}
  */
  readonly isActive?: boolean | cdktf.IResolvable;
  /**
  * Display name of the alert contact. For mobile push contacts, this is also sent as the device name during creation.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/alert_contact#name AlertContact#name}
  */
  readonly name: string;
  /**
  * Notification event setting: `up_and_down`, `down`, `up`, or `none`.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/alert_contact#notification_events AlertContact#notification_events}
  */
  readonly notificationEvents?: string;
  /**
  * OneSignal subscription ID. Required when creating `mobile_app_ios` or `mobile_app_android` contacts.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/alert_contact#one_signal_subscription_id AlertContact#one_signal_subscription_id}
  */
  readonly oneSignalSubscriptionId?: string;
  /**
  * OneSignal user ID. Required when creating `mobile_app_ios` or `mobile_app_android` contacts. The public API does not return this value after creation, so imported resources leave it unset.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/alert_contact#one_signal_user_id AlertContact#one_signal_user_id}
  */
  readonly oneSignalUserId?: string;
  /**
  * Optional mobile push token for `mobile_app_ios` or `mobile_app_android` contacts.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/alert_contact#push_token AlertContact#push_token}
  */
  readonly pushToken?: string;
  /**
  * Whether SSL expiration reminders are enabled for this alert contact.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/alert_contact#ssl_expiration_reminder AlertContact#ssl_expiration_reminder}
  */
  readonly sslExpirationReminder?: boolean | cdktf.IResolvable;
  /**
  * The personal alert contact type. Creatable values are `email`, `mobile_app_ios`, and `mobile_app_android`. The values `mobile_app_old` and `mobile_app` remain accepted as deprecated aliases; update them to their platform-specific replacements by October 10, 2026.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/alert_contact#type AlertContact#type}
  */
  readonly type: string;
  /**
  * Email address for `email` alert contacts. This is not used for mobile push contacts; use `push_token` for mobile push tokens.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/alert_contact#value AlertContact#value}
  */
  readonly value?: string;
}

/**
* Represents a {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/alert_contact uptimerobot_alert_contact}
*/
export class AlertContact extends cdktf.TerraformResource {

  // =================
  // STATIC PROPERTIES
  // =================
  public static readonly tfResourceType = "uptimerobot_alert_contact";

  // ==============
  // STATIC Methods
  // ==============
  /**
  * Generates CDKTF code for importing a AlertContact resource upon running "cdktf plan <stack-name>"
  * @param scope The scope in which to define this construct
  * @param importToId The construct id used in the generated config for the AlertContact to import
  * @param importFromId The id of the existing AlertContact that should be imported. Refer to the {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/alert_contact#import import section} in the documentation of this resource for the id to use
  * @param provider? Optional instance of the provider where the AlertContact to import is found
  */
  public static generateConfigForImport(scope: Construct, importToId: string, importFromId: string, provider?: cdktf.TerraformProvider) {
        return new cdktf.ImportableResource(scope, importToId, { terraformResourceType: "uptimerobot_alert_contact", importId: importFromId, provider });
      }

  // ===========
  // INITIALIZER
  // ===========

  /**
  * Create a new {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/alert_contact uptimerobot_alert_contact} Resource
  *
  * @param scope The scope in which to define this construct
  * @param id The scoped construct ID. Must be unique amongst siblings in the same scope
  * @param options AlertContactConfig
  */
  public constructor(scope: Construct, id: string, config: AlertContactConfig) {
    super(scope, id, {
      terraformResourceType: 'uptimerobot_alert_contact',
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
    this._androidPushDownChannel = config.androidPushDownChannel;
    this._androidPushUpChannel = config.androidPushUpChannel;
    this._deviceFingerprint = config.deviceFingerprint;
    this._isActive = config.isActive;
    this._name = config.name;
    this._notificationEvents = config.notificationEvents;
    this._oneSignalSubscriptionId = config.oneSignalSubscriptionId;
    this._oneSignalUserId = config.oneSignalUserId;
    this._pushToken = config.pushToken;
    this._sslExpirationReminder = config.sslExpirationReminder;
    this._type = config.type;
    this._value = config.value;
  }

  // ==========
  // ATTRIBUTES
  // ==========

  // android_push_down_channel - computed: true, optional: true, required: false
  private _androidPushDownChannel?: string; 
  public get androidPushDownChannel() {
    return this.getStringAttribute('android_push_down_channel');
  }
  public set androidPushDownChannel(value: string) {
    this._androidPushDownChannel = value;
  }
  public resetAndroidPushDownChannel() {
    this._androidPushDownChannel = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get androidPushDownChannelInput() {
    return this._androidPushDownChannel;
  }

  // android_push_up_channel - computed: true, optional: true, required: false
  private _androidPushUpChannel?: string; 
  public get androidPushUpChannel() {
    return this.getStringAttribute('android_push_up_channel');
  }
  public set androidPushUpChannel(value: string) {
    this._androidPushUpChannel = value;
  }
  public resetAndroidPushUpChannel() {
    this._androidPushUpChannel = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get androidPushUpChannelInput() {
    return this._androidPushUpChannel;
  }

  // device_fingerprint - computed: false, optional: true, required: false
  private _deviceFingerprint?: string; 
  public get deviceFingerprint() {
    return this.getStringAttribute('device_fingerprint');
  }
  public set deviceFingerprint(value: string) {
    this._deviceFingerprint = value;
  }
  public resetDeviceFingerprint() {
    this._deviceFingerprint = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get deviceFingerprintInput() {
    return this._deviceFingerprint;
  }

  // id - computed: true, optional: false, required: false
  public get id() {
    return this.getStringAttribute('id');
  }

  // is_active - computed: true, optional: true, required: false
  private _isActive?: boolean | cdktf.IResolvable; 
  public get isActive() {
    return this.getBooleanAttribute('is_active');
  }
  public set isActive(value: boolean | cdktf.IResolvable) {
    this._isActive = value;
  }
  public resetIsActive() {
    this._isActive = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get isActiveInput() {
    return this._isActive;
  }

  // mobile_provider_id - computed: true, optional: false, required: false
  public get mobileProviderId() {
    return this.getNumberAttribute('mobile_provider_id');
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

  // notification_events - computed: true, optional: true, required: false
  private _notificationEvents?: string; 
  public get notificationEvents() {
    return this.getStringAttribute('notification_events');
  }
  public set notificationEvents(value: string) {
    this._notificationEvents = value;
  }
  public resetNotificationEvents() {
    this._notificationEvents = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get notificationEventsInput() {
    return this._notificationEvents;
  }

  // one_signal_subscription_id - computed: true, optional: true, required: false
  private _oneSignalSubscriptionId?: string; 
  public get oneSignalSubscriptionId() {
    return this.getStringAttribute('one_signal_subscription_id');
  }
  public set oneSignalSubscriptionId(value: string) {
    this._oneSignalSubscriptionId = value;
  }
  public resetOneSignalSubscriptionId() {
    this._oneSignalSubscriptionId = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get oneSignalSubscriptionIdInput() {
    return this._oneSignalSubscriptionId;
  }

  // one_signal_user_id - computed: false, optional: true, required: false
  private _oneSignalUserId?: string; 
  public get oneSignalUserId() {
    return this.getStringAttribute('one_signal_user_id');
  }
  public set oneSignalUserId(value: string) {
    this._oneSignalUserId = value;
  }
  public resetOneSignalUserId() {
    this._oneSignalUserId = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get oneSignalUserIdInput() {
    return this._oneSignalUserId;
  }

  // org_alert_contact_id - computed: true, optional: false, required: false
  public get orgAlertContactId() {
    return this.getNumberAttribute('org_alert_contact_id');
  }

  // push_token - computed: true, optional: true, required: false
  private _pushToken?: string; 
  public get pushToken() {
    return this.getStringAttribute('push_token');
  }
  public set pushToken(value: string) {
    this._pushToken = value;
  }
  public resetPushToken() {
    this._pushToken = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get pushTokenInput() {
    return this._pushToken;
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

  // value - computed: true, optional: true, required: false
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
      android_push_down_channel: cdktf.stringToTerraform(this._androidPushDownChannel),
      android_push_up_channel: cdktf.stringToTerraform(this._androidPushUpChannel),
      device_fingerprint: cdktf.stringToTerraform(this._deviceFingerprint),
      is_active: cdktf.booleanToTerraform(this._isActive),
      name: cdktf.stringToTerraform(this._name),
      notification_events: cdktf.stringToTerraform(this._notificationEvents),
      one_signal_subscription_id: cdktf.stringToTerraform(this._oneSignalSubscriptionId),
      one_signal_user_id: cdktf.stringToTerraform(this._oneSignalUserId),
      push_token: cdktf.stringToTerraform(this._pushToken),
      ssl_expiration_reminder: cdktf.booleanToTerraform(this._sslExpirationReminder),
      type: cdktf.stringToTerraform(this._type),
      value: cdktf.stringToTerraform(this._value),
    };
  }

  protected synthesizeHclAttributes(): { [name: string]: any } {
    const attrs = {
      android_push_down_channel: {
        value: cdktf.stringToHclTerraform(this._androidPushDownChannel),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      android_push_up_channel: {
        value: cdktf.stringToHclTerraform(this._androidPushUpChannel),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      device_fingerprint: {
        value: cdktf.stringToHclTerraform(this._deviceFingerprint),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      is_active: {
        value: cdktf.booleanToHclTerraform(this._isActive),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      name: {
        value: cdktf.stringToHclTerraform(this._name),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      notification_events: {
        value: cdktf.stringToHclTerraform(this._notificationEvents),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      one_signal_subscription_id: {
        value: cdktf.stringToHclTerraform(this._oneSignalSubscriptionId),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      one_signal_user_id: {
        value: cdktf.stringToHclTerraform(this._oneSignalUserId),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      push_token: {
        value: cdktf.stringToHclTerraform(this._pushToken),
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
