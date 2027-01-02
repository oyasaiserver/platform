// https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp_announcement
// generated from terraform resource schema

import { Construct } from 'constructs';
import * as cdktf from 'cdktf';

// Configuration

export interface PspAnnouncementConfig extends cdktf.TerraformMetaArguments {
  /**
  * Announcement content.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp_announcement#content PspAnnouncement#content}
  */
  readonly content: string;
  /**
  * Optional announcement end date as an RFC3339 timestamp. Omit or set to null to leave the announcement without an end date.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp_announcement#end_date PspAnnouncement#end_date}
  */
  readonly endDate?: string;
  /**
  * Whether this announcement is pinned on its public status page. Omit this attribute to leave pinned-announcement ownership unmanaged by this resource.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp_announcement#is_pinned PspAnnouncement#is_pinned}
  */
  readonly isPinned?: boolean | cdktf.IResolvable;
  /**
  * Public status page ID that owns this announcement.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp_announcement#psp_id PspAnnouncement#psp_id}
  */
  readonly pspId: number;
  /**
  * Announcement start date as an RFC3339 timestamp, for example 2030-01-01T00:00:00Z. Omit or set to null with status = published to publish immediately. When omitted, the API manages the start date and Terraform records the returned value.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp_announcement#start_date PspAnnouncement#start_date}
  */
  readonly startDate?: string;
  /**
  * Announcement status. Valid values are offline, pending, published, and archived.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp_announcement#status PspAnnouncement#status}
  */
  readonly status?: string;
  /**
  * Announcement title.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp_announcement#title PspAnnouncement#title}
  */
  readonly title: string;
  /**
  * Announcement type. Valid values are info, maintenance, and issue.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp_announcement#type PspAnnouncement#type}
  */
  readonly type?: string;
}

/**
* Represents a {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp_announcement uptimerobot_psp_announcement}
*/
export class PspAnnouncement extends cdktf.TerraformResource {

  // =================
  // STATIC PROPERTIES
  // =================
  public static readonly tfResourceType = "uptimerobot_psp_announcement";

  // ==============
  // STATIC Methods
  // ==============
  /**
  * Generates CDKTF code for importing a PspAnnouncement resource upon running "cdktf plan <stack-name>"
  * @param scope The scope in which to define this construct
  * @param importToId The construct id used in the generated config for the PspAnnouncement to import
  * @param importFromId The id of the existing PspAnnouncement that should be imported. Refer to the {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp_announcement#import import section} in the documentation of this resource for the id to use
  * @param provider? Optional instance of the provider where the PspAnnouncement to import is found
  */
  public static generateConfigForImport(scope: Construct, importToId: string, importFromId: string, provider?: cdktf.TerraformProvider) {
        return new cdktf.ImportableResource(scope, importToId, { terraformResourceType: "uptimerobot_psp_announcement", importId: importFromId, provider });
      }

  // ===========
  // INITIALIZER
  // ===========

  /**
  * Create a new {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/resources/psp_announcement uptimerobot_psp_announcement} Resource
  *
  * @param scope The scope in which to define this construct
  * @param id The scoped construct ID. Must be unique amongst siblings in the same scope
  * @param options PspAnnouncementConfig
  */
  public constructor(scope: Construct, id: string, config: PspAnnouncementConfig) {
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
    this._content = config.content;
    this._endDate = config.endDate;
    this._isPinned = config.isPinned;
    this._pspId = config.pspId;
    this._startDate = config.startDate;
    this._status = config.status;
    this._title = config.title;
    this._type = config.type;
  }

  // ==========
  // ATTRIBUTES
  // ==========

  // content - computed: false, optional: false, required: true
  private _content?: string; 
  public get content() {
    return this.getStringAttribute('content');
  }
  public set content(value: string) {
    this._content = value;
  }
  // Temporarily expose input value. Use with caution.
  public get contentInput() {
    return this._content;
  }

  // creation_date - computed: true, optional: false, required: false
  public get creationDate() {
    return this.getStringAttribute('creation_date');
  }

  // end_date - computed: false, optional: true, required: false
  private _endDate?: string; 
  public get endDate() {
    return this.getStringAttribute('end_date');
  }
  public set endDate(value: string) {
    this._endDate = value;
  }
  public resetEndDate() {
    this._endDate = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get endDateInput() {
    return this._endDate;
  }

  // id - computed: true, optional: false, required: false
  public get id() {
    return this.getStringAttribute('id');
  }

  // is_pinned - computed: false, optional: true, required: false
  private _isPinned?: boolean | cdktf.IResolvable; 
  public get isPinned() {
    return this.getBooleanAttribute('is_pinned');
  }
  public set isPinned(value: boolean | cdktf.IResolvable) {
    this._isPinned = value;
  }
  public resetIsPinned() {
    this._isPinned = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get isPinnedInput() {
    return this._isPinned;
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

  // start_date - computed: true, optional: true, required: false
  private _startDate?: string; 
  public get startDate() {
    return this.getStringAttribute('start_date');
  }
  public set startDate(value: string) {
    this._startDate = value;
  }
  public resetStartDate() {
    this._startDate = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get startDateInput() {
    return this._startDate;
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

  // title - computed: false, optional: false, required: true
  private _title?: string; 
  public get title() {
    return this.getStringAttribute('title');
  }
  public set title(value: string) {
    this._title = value;
  }
  // Temporarily expose input value. Use with caution.
  public get titleInput() {
    return this._title;
  }

  // type - computed: true, optional: true, required: false
  private _type?: string; 
  public get type() {
    return this.getStringAttribute('type');
  }
  public set type(value: string) {
    this._type = value;
  }
  public resetType() {
    this._type = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get typeInput() {
    return this._type;
  }

  // =========
  // SYNTHESIS
  // =========

  protected synthesizeAttributes(): { [name: string]: any } {
    return {
      content: cdktf.stringToTerraform(this._content),
      end_date: cdktf.stringToTerraform(this._endDate),
      is_pinned: cdktf.booleanToTerraform(this._isPinned),
      psp_id: cdktf.numberToTerraform(this._pspId),
      start_date: cdktf.stringToTerraform(this._startDate),
      status: cdktf.stringToTerraform(this._status),
      title: cdktf.stringToTerraform(this._title),
      type: cdktf.stringToTerraform(this._type),
    };
  }

  protected synthesizeHclAttributes(): { [name: string]: any } {
    const attrs = {
      content: {
        value: cdktf.stringToHclTerraform(this._content),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      end_date: {
        value: cdktf.stringToHclTerraform(this._endDate),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      is_pinned: {
        value: cdktf.booleanToHclTerraform(this._isPinned),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      psp_id: {
        value: cdktf.numberToHclTerraform(this._pspId),
        isBlock: false,
        type: "simple",
        storageClassType: "number",
      },
      start_date: {
        value: cdktf.stringToHclTerraform(this._startDate),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      status: {
        value: cdktf.stringToHclTerraform(this._status),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      title: {
        value: cdktf.stringToHclTerraform(this._title),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      type: {
        value: cdktf.stringToHclTerraform(this._type),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
    };

    // remove undefined attributes
    return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined ))
  }
}
