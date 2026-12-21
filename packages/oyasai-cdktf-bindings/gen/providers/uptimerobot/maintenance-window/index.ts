// https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/maintenance_window
// generated from terraform resource schema

import { Construct } from 'constructs';
import * as cdktf from 'cdktf';

// Configuration

export interface MaintenanceWindowConfig extends cdktf.TerraformMetaArguments {
  /**
  * Automatically add new monitors to maintenance window
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/maintenance_window#auto_add_monitors MaintenanceWindow#auto_add_monitors}
  */
  readonly autoAddMonitors?: boolean | cdktf.IResolvable;
  /**
  * Date of the maintenance window (format: YYYY-MM-DD)
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/maintenance_window#date MaintenanceWindow#date}
  */
  readonly date?: string;
  /**
  * Only for interval = "weekly" or "monthly". Weekly: 1=Mon..7=Sun. Monthly: 1..31, or -1 (last day of month).Invalid values are silently ignored by the API.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/maintenance_window#days MaintenanceWindow#days}
  */
  readonly days?: number[];
  /**
  * Duration of the maintenance window in minutes
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/maintenance_window#duration MaintenanceWindow#duration}
  */
  readonly duration: number;
  /**
  * Interval of maintenance window (once, daily, weekly, monthly)
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/maintenance_window#interval MaintenanceWindow#interval}
  */
  readonly interval: string;
  /**
  * Set of monitor IDs assigned to the maintenance window. Use [0] to auto-add all monitors.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/maintenance_window#monitor_ids MaintenanceWindow#monitor_ids}
  */
  readonly monitorIds?: number[];
  /**
  * Name of the maintenance window
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/maintenance_window#name MaintenanceWindow#name}
  */
  readonly name: string;
  /**
  * Time of the maintenance window (format: HH:mm:ss)
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/maintenance_window#time MaintenanceWindow#time}
  */
  readonly time: string;
}

/**
* Represents a {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/maintenance_window uptimerobot_maintenance_window}
*/
export class MaintenanceWindow extends cdktf.TerraformResource {

  // =================
  // STATIC PROPERTIES
  // =================
  public static readonly tfResourceType = "uptimerobot_maintenance_window";

  // ==============
  // STATIC Methods
  // ==============
  /**
  * Generates CDKTF code for importing a MaintenanceWindow resource upon running "cdktf plan <stack-name>"
  * @param scope The scope in which to define this construct
  * @param importToId The construct id used in the generated config for the MaintenanceWindow to import
  * @param importFromId The id of the existing MaintenanceWindow that should be imported. Refer to the {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/maintenance_window#import import section} in the documentation of this resource for the id to use
  * @param provider? Optional instance of the provider where the MaintenanceWindow to import is found
  */
  public static generateConfigForImport(scope: Construct, importToId: string, importFromId: string, provider?: cdktf.TerraformProvider) {
        return new cdktf.ImportableResource(scope, importToId, { terraformResourceType: "uptimerobot_maintenance_window", importId: importFromId, provider });
      }

  // ===========
  // INITIALIZER
  // ===========

  /**
  * Create a new {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/maintenance_window uptimerobot_maintenance_window} Resource
  *
  * @param scope The scope in which to define this construct
  * @param id The scoped construct ID. Must be unique amongst siblings in the same scope
  * @param options MaintenanceWindowConfig
  */
  public constructor(scope: Construct, id: string, config: MaintenanceWindowConfig) {
    super(scope, id, {
      terraformResourceType: 'uptimerobot_maintenance_window',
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
    this._date = config.date;
    this._days = config.days;
    this._duration = config.duration;
    this._interval = config.interval;
    this._monitorIds = config.monitorIds;
    this._name = config.name;
    this._time = config.time;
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

  // date - computed: false, optional: true, required: false
  private _date?: string; 
  public get date() {
    return this.getStringAttribute('date');
  }
  public set date(value: string) {
    this._date = value;
  }
  public resetDate() {
    this._date = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get dateInput() {
    return this._date;
  }

  // days - computed: false, optional: true, required: false
  private _days?: number[]; 
  public get days() {
    return cdktf.Token.asNumberList(cdktf.Fn.tolist(this.getNumberListAttribute('days')));
  }
  public set days(value: number[]) {
    this._days = value;
  }
  public resetDays() {
    this._days = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get daysInput() {
    return this._days;
  }

  // duration - computed: false, optional: false, required: true
  private _duration?: number; 
  public get duration() {
    return this.getNumberAttribute('duration');
  }
  public set duration(value: number) {
    this._duration = value;
  }
  // Temporarily expose input value. Use with caution.
  public get durationInput() {
    return this._duration;
  }

  // id - computed: true, optional: false, required: false
  public get id() {
    return this.getStringAttribute('id');
  }

  // interval - computed: false, optional: false, required: true
  private _interval?: string; 
  public get interval() {
    return this.getStringAttribute('interval');
  }
  public set interval(value: string) {
    this._interval = value;
  }
  // Temporarily expose input value. Use with caution.
  public get intervalInput() {
    return this._interval;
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

  // status - computed: true, optional: false, required: false
  public get status() {
    return this.getStringAttribute('status');
  }

  // time - computed: false, optional: false, required: true
  private _time?: string; 
  public get time() {
    return this.getStringAttribute('time');
  }
  public set time(value: string) {
    this._time = value;
  }
  // Temporarily expose input value. Use with caution.
  public get timeInput() {
    return this._time;
  }

  // =========
  // SYNTHESIS
  // =========

  protected synthesizeAttributes(): { [name: string]: any } {
    return {
      auto_add_monitors: cdktf.booleanToTerraform(this._autoAddMonitors),
      date: cdktf.stringToTerraform(this._date),
      days: cdktf.listMapper(cdktf.numberToTerraform, false)(this._days),
      duration: cdktf.numberToTerraform(this._duration),
      interval: cdktf.stringToTerraform(this._interval),
      monitor_ids: cdktf.listMapper(cdktf.numberToTerraform, false)(this._monitorIds),
      name: cdktf.stringToTerraform(this._name),
      time: cdktf.stringToTerraform(this._time),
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
      date: {
        value: cdktf.stringToHclTerraform(this._date),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      days: {
        value: cdktf.listMapperHcl(cdktf.numberToHclTerraform, false)(this._days),
        isBlock: false,
        type: "set",
        storageClassType: "numberList",
      },
      duration: {
        value: cdktf.numberToHclTerraform(this._duration),
        isBlock: false,
        type: "simple",
        storageClassType: "number",
      },
      interval: {
        value: cdktf.stringToHclTerraform(this._interval),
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
      name: {
        value: cdktf.stringToHclTerraform(this._name),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      time: {
        value: cdktf.stringToHclTerraform(this._time),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
    };

    // remove undefined attributes
    return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined ))
  }
}
