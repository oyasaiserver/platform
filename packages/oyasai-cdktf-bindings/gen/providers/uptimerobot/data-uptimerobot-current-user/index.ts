// https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/current_user
// generated from terraform resource schema

import { Construct } from 'constructs';
import * as cdktf from 'cdktf';

// Configuration

export interface DataUptimerobotCurrentUserConfig extends cdktf.TerraformMetaArguments {
}

/**
* Represents a {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/current_user uptimerobot_current_user}
*/
export class DataUptimerobotCurrentUser extends cdktf.TerraformDataSource {

  // =================
  // STATIC PROPERTIES
  // =================
  public static readonly tfResourceType = "uptimerobot_current_user";

  // ==============
  // STATIC Methods
  // ==============
  /**
  * Generates CDKTF code for importing a DataUptimerobotCurrentUser resource upon running "cdktf plan <stack-name>"
  * @param scope The scope in which to define this construct
  * @param importToId The construct id used in the generated config for the DataUptimerobotCurrentUser to import
  * @param importFromId The id of the existing DataUptimerobotCurrentUser that should be imported. Refer to the {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/current_user#import import section} in the documentation of this resource for the id to use
  * @param provider? Optional instance of the provider where the DataUptimerobotCurrentUser to import is found
  */
  public static generateConfigForImport(scope: Construct, importToId: string, importFromId: string, provider?: cdktf.TerraformProvider) {
        return new cdktf.ImportableResource(scope, importToId, { terraformResourceType: "uptimerobot_current_user", importId: importFromId, provider });
      }

  // ===========
  // INITIALIZER
  // ===========

  /**
  * Create a new {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/current_user uptimerobot_current_user} Data Source
  *
  * @param scope The scope in which to define this construct
  * @param id The scoped construct ID. Must be unique amongst siblings in the same scope
  * @param options DataUptimerobotCurrentUserConfig = {}
  */
  public constructor(scope: Construct, id: string, config: DataUptimerobotCurrentUserConfig = {}) {
    super(scope, id, {
      terraformResourceType: 'uptimerobot_current_user',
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
  }

  // ==========
  // ATTRIBUTES
  // ==========

  // email - computed: true, optional: false, required: false
  public get email() {
    return this.getStringAttribute('email');
  }

  // full_name - computed: true, optional: false, required: false
  public get fullName() {
    return this.getStringAttribute('full_name');
  }

  // id - computed: true, optional: false, required: false
  public get id() {
    return this.getStringAttribute('id');
  }

  // monitor_limit - computed: true, optional: false, required: false
  public get monitorLimit() {
    return this.getNumberAttribute('monitor_limit');
  }

  // monitors_count - computed: true, optional: false, required: false
  public get monitorsCount() {
    return this.getNumberAttribute('monitors_count');
  }

  // plan - computed: true, optional: false, required: false
  public get plan() {
    return this.getStringAttribute('plan');
  }

  // sms_credits - computed: true, optional: false, required: false
  public get smsCredits() {
    return this.getNumberAttribute('sms_credits');
  }

  // subscription_expiration_date - computed: true, optional: false, required: false
  public get subscriptionExpirationDate() {
    return this.getStringAttribute('subscription_expiration_date');
  }

  // subscription_monitor_limit - computed: true, optional: false, required: false
  public get subscriptionMonitorLimit() {
    return this.getNumberAttribute('subscription_monitor_limit');
  }

  // subscription_status - computed: true, optional: false, required: false
  public get subscriptionStatus() {
    return this.getStringAttribute('subscription_status');
  }

  // =========
  // SYNTHESIS
  // =========

  protected synthesizeAttributes(): { [name: string]: any } {
    return {
    };
  }

  protected synthesizeHclAttributes(): { [name: string]: any } {
    const attrs = {
    };
    return attrs;
  }
}
