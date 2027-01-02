// https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/psp_announcement
// generated from terraform resource schema

import { Construct } from 'constructs';
import * as cdktf from 'cdktf';

// Configuration

export interface DataUptimerobotPspAnnouncementConfig extends cdktf.TerraformMetaArguments {
  /**
  * The PSP announcement ID. Configure this with `psp_id` for an exact lookup, or omit it and configure `title`.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/psp_announcement#id DataUptimerobotPspAnnouncement#id}
  *
  * Please be aware that the id field is automatically added to all resources in Terraform providers using a Terraform provider SDK version below 2.
  * If you experience problems setting this value it might not be settable. Please take a look at the provider documentation to ensure it should be settable.
  */
  readonly id?: string;
  /**
  * Public status page ID that owns this announcement.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/psp_announcement#psp_id DataUptimerobotPspAnnouncement#psp_id}
  */
  readonly pspId: number;
  /**
  * The exact PSP announcement title. Announcement titles are not guaranteed unique within a PSP; if multiple announcements match, configure `id` instead.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/psp_announcement#title DataUptimerobotPspAnnouncement#title}
  */
  readonly title?: string;
}

/**
* Represents a {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/psp_announcement uptimerobot_psp_announcement}
*/
export class DataUptimerobotPspAnnouncement extends cdktf.TerraformDataSource {

  // =================
  // STATIC PROPERTIES
  // =================
  public static readonly tfResourceType = "uptimerobot_psp_announcement";

  // ==============
  // STATIC Methods
  // ==============
  /**
  * Generates CDKTF code for importing a DataUptimerobotPspAnnouncement resource upon running "cdktf plan <stack-name>"
  * @param scope The scope in which to define this construct
  * @param importToId The construct id used in the generated config for the DataUptimerobotPspAnnouncement to import
  * @param importFromId The id of the existing DataUptimerobotPspAnnouncement that should be imported. Refer to the {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/psp_announcement#import import section} in the documentation of this resource for the id to use
  * @param provider? Optional instance of the provider where the DataUptimerobotPspAnnouncement to import is found
  */
  public static generateConfigForImport(scope: Construct, importToId: string, importFromId: string, provider?: cdktf.TerraformProvider) {
        return new cdktf.ImportableResource(scope, importToId, { terraformResourceType: "uptimerobot_psp_announcement", importId: importFromId, provider });
      }

  // ===========
  // INITIALIZER
  // ===========

  /**
  * Create a new {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/psp_announcement uptimerobot_psp_announcement} Data Source
  *
  * @param scope The scope in which to define this construct
  * @param id The scoped construct ID. Must be unique amongst siblings in the same scope
  * @param options DataUptimerobotPspAnnouncementConfig
  */
  public constructor(scope: Construct, id: string, config: DataUptimerobotPspAnnouncementConfig) {
    super(scope, id, {
      terraformResourceType: 'uptimerobot_psp_announcement',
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
    this._pspId = config.pspId;
    this._title = config.title;
  }

  // ==========
  // ATTRIBUTES
  // ==========

  // content - computed: true, optional: false, required: false
  public get content() {
    return this.getStringAttribute('content');
  }

  // creation_date - computed: true, optional: false, required: false
  public get creationDate() {
    return this.getStringAttribute('creation_date');
  }

  // end_date - computed: true, optional: false, required: false
  public get endDate() {
    return this.getStringAttribute('end_date');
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

  // is_pinned - computed: true, optional: false, required: false
  public get isPinned() {
    return this.getBooleanAttribute('is_pinned');
  }

  // psp_id - computed: false, optional: false, required: true
  private _pspId?: number; 
  public get pspId() {
    return this.getNumberAttribute('psp_id');
  }
  public set pspId(value: number) {
    this._pspId = value;
  }
  // Temporarily expose input value. Use with caution.
  public get pspIdInput() {
    return this._pspId;
  }

  // start_date - computed: true, optional: false, required: false
  public get startDate() {
    return this.getStringAttribute('start_date');
  }

  // status - computed: true, optional: false, required: false
  public get status() {
    return this.getStringAttribute('status');
  }

  // title - computed: true, optional: true, required: false
  private _title?: string; 
  public get title() {
    return this.getStringAttribute('title');
  }
  public set title(value: string) {
    this._title = value;
  }
  public resetTitle() {
    this._title = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get titleInput() {
    return this._title;
  }

  // type - computed: true, optional: false, required: false
  public get type() {
    return this.getStringAttribute('type');
  }

  // =========
  // SYNTHESIS
  // =========

  protected synthesizeAttributes(): { [name: string]: any } {
    return {
      id: cdktf.stringToTerraform(this._id),
      psp_id: cdktf.numberToTerraform(this._pspId),
      title: cdktf.stringToTerraform(this._title),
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
      psp_id: {
        value: cdktf.numberToHclTerraform(this._pspId),
        isBlock: false,
        type: "simple",
        storageClassType: "number",
      },
      title: {
        value: cdktf.stringToHclTerraform(this._title),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
    };

    // remove undefined attributes
    return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined ))
  }
}
