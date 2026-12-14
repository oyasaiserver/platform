// https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/security_insights_configuration
// generated from terraform resource schema

import { Construct } from 'constructs';
import * as cdktf from 'cdktf';

// Configuration

export interface SecurityInsightsConfigurationConfig extends cdktf.TerraformMetaArguments {
  /**
  * Identifier.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/security_insights_configuration#account_id SecurityInsightsConfiguration#account_id}
  */
  readonly accountId: string;
  /**
  * Enable or disable scans for the account.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/security_insights_configuration#scans_enabled SecurityInsightsConfiguration#scans_enabled}
  */
  readonly scansEnabled: boolean | cdktf.IResolvable;
}

/**
* Represents a {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/security_insights_configuration cloudflare_security_insights_configuration}
*/
export class SecurityInsightsConfiguration extends cdktf.TerraformResource {

  // =================
  // STATIC PROPERTIES
  // =================
  public static readonly tfResourceType = "cloudflare_security_insights_configuration";

  // ==============
  // STATIC Methods
  // ==============
  /**
  * Generates CDKTF code for importing a SecurityInsightsConfiguration resource upon running "cdktf plan <stack-name>"
  * @param scope The scope in which to define this construct
  * @param importToId The construct id used in the generated config for the SecurityInsightsConfiguration to import
  * @param importFromId The id of the existing SecurityInsightsConfiguration that should be imported. Refer to the {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/security_insights_configuration#import import section} in the documentation of this resource for the id to use
  * @param provider? Optional instance of the provider where the SecurityInsightsConfiguration to import is found
  */
  public static generateConfigForImport(scope: Construct, importToId: string, importFromId: string, provider?: cdktf.TerraformProvider) {
        return new cdktf.ImportableResource(scope, importToId, { terraformResourceType: "cloudflare_security_insights_configuration", importId: importFromId, provider });
      }

  // ===========
  // INITIALIZER
  // ===========

  /**
  * Create a new {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/security_insights_configuration cloudflare_security_insights_configuration} Resource
  *
  * @param scope The scope in which to define this construct
  * @param id The scoped construct ID. Must be unique amongst siblings in the same scope
  * @param options SecurityInsightsConfigurationConfig
  */
  public constructor(scope: Construct, id: string, config: SecurityInsightsConfigurationConfig) {
    super(scope, id, {
      terraformResourceType: 'cloudflare_security_insights_configuration',
      terraformGeneratorMetadata: {
        providerName: 'cloudflare',
        providerVersion: '5.30.0'
      },
      provider: config.provider,
      dependsOn: config.dependsOn,
      count: config.count,
      lifecycle: config.lifecycle,
      provisioners: config.provisioners,
      connection: config.connection,
      forEach: config.forEach
    });
    this._accountId = config.accountId;
    this._scansEnabled = config.scansEnabled;
  }

  // ==========
  // ATTRIBUTES
  // ==========

  // account_id - computed: false, optional: false, required: true
  private _accountId?: string; 
  public get accountId() {
    return this.getStringAttribute('account_id');
  }
  public set accountId(value: string) {
    this._accountId = value;
  }
  // Temporarily expose input value. Use with caution.
  public get accountIdInput() {
    return this._accountId;
  }

  // id - computed: true, optional: false, required: false
  public get id() {
    return this.getStringAttribute('id');
  }

  // scans_enabled - computed: false, optional: false, required: true
  private _scansEnabled?: boolean | cdktf.IResolvable; 
  public get scansEnabled() {
    return this.getBooleanAttribute('scans_enabled');
  }
  public set scansEnabled(value: boolean | cdktf.IResolvable) {
    this._scansEnabled = value;
  }
  // Temporarily expose input value. Use with caution.
  public get scansEnabledInput() {
    return this._scansEnabled;
  }

  // =========
  // SYNTHESIS
  // =========

  protected synthesizeAttributes(): { [name: string]: any } {
    return {
      account_id: cdktf.stringToTerraform(this._accountId),
      scans_enabled: cdktf.booleanToTerraform(this._scansEnabled),
    };
  }

  protected synthesizeHclAttributes(): { [name: string]: any } {
    const attrs = {
      account_id: {
        value: cdktf.stringToHclTerraform(this._accountId),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      scans_enabled: {
        value: cdktf.booleanToHclTerraform(this._scansEnabled),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
    };

    // remove undefined attributes
    return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined ))
  }
}
