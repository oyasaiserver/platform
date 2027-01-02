// https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor_group
// generated from terraform resource schema

import { Construct } from 'constructs';
import * as cdktf from 'cdktf';

// Configuration

export interface MonitorGroupConfig extends cdktf.TerraformMetaArguments {
  /**
  * Optional monitor group ID where monitors should be moved when this group is destroyed. If omitted, the API moves monitors to the default group.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor_group#monitors_new_group_id MonitorGroup#monitors_new_group_id}
  */
  readonly monitorsNewGroupId?: number;
  /**
  * Name of the monitor group
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor_group#name MonitorGroup#name}
  */
  readonly name: string;
}

/**
* Represents a {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor_group uptimerobot_monitor_group}
*/
export class MonitorGroup extends cdktf.TerraformResource {

  // =================
  // STATIC PROPERTIES
  // =================
  public static readonly tfResourceType = "uptimerobot_monitor_group";

  // ==============
  // STATIC Methods
  // ==============
  /**
  * Generates CDKTF code for importing a MonitorGroup resource upon running "cdktf plan <stack-name>"
  * @param scope The scope in which to define this construct
  * @param importToId The construct id used in the generated config for the MonitorGroup to import
  * @param importFromId The id of the existing MonitorGroup that should be imported. Refer to the {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor_group#import import section} in the documentation of this resource for the id to use
  * @param provider? Optional instance of the provider where the MonitorGroup to import is found
  */
  public static generateConfigForImport(scope: Construct, importToId: string, importFromId: string, provider?: cdktf.TerraformProvider) {
        return new cdktf.ImportableResource(scope, importToId, { terraformResourceType: "uptimerobot_monitor_group", importId: importFromId, provider });
      }

  // ===========
  // INITIALIZER
  // ===========

  /**
  * Create a new {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/monitor_group uptimerobot_monitor_group} Resource
  *
  * @param scope The scope in which to define this construct
  * @param id The scoped construct ID. Must be unique amongst siblings in the same scope
  * @param options MonitorGroupConfig
  */
  public constructor(scope: Construct, id: string, config: MonitorGroupConfig) {
    super(scope, id, {
      terraformResourceType: 'uptimerobot_monitor_group',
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
    this._monitorsNewGroupId = config.monitorsNewGroupId;
    this._name = config.name;
  }

  // ==========
  // ATTRIBUTES
  // ==========

  // created_at - computed: true, optional: false, required: false
  public get createdAt() {
    return this.getStringAttribute('created_at');
  }

  // id - computed: true, optional: false, required: false
  public get id() {
    return this.getStringAttribute('id');
  }

  // monitors_new_group_id - computed: false, optional: true, required: false
  private _monitorsNewGroupId?: number; 
  public get monitorsNewGroupId() {
    return this.getNumberAttribute('monitors_new_group_id');
  }
  public set monitorsNewGroupId(value: number) {
    this._monitorsNewGroupId = value;
  }
  public resetMonitorsNewGroupId() {
    this._monitorsNewGroupId = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get monitorsNewGroupIdInput() {
    return this._monitorsNewGroupId;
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

  // updated_at - computed: true, optional: false, required: false
  public get updatedAt() {
    return this.getStringAttribute('updated_at');
  }

  // =========
  // SYNTHESIS
  // =========

  protected synthesizeAttributes(): { [name: string]: any } {
    return {
      monitors_new_group_id: cdktf.numberToTerraform(this._monitorsNewGroupId),
      name: cdktf.stringToTerraform(this._name),
    };
  }

  protected synthesizeHclAttributes(): { [name: string]: any } {
    const attrs = {
      monitors_new_group_id: {
        value: cdktf.numberToHclTerraform(this._monitorsNewGroupId),
        isBlock: false,
        type: "simple",
        storageClassType: "number",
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
