// https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/dynamic_secret_openrouter
// generated from terraform resource schema

import { Construct } from 'constructs';
import * as cdktf from 'cdktf';

// Configuration

export interface DynamicSecretOpenrouterConfig extends cdktf.TerraformMetaArguments {
  /**
  * The configuration of the dynamic secret
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/dynamic_secret_openrouter#configuration DynamicSecretOpenrouter#configuration}
  */
  readonly configuration: DynamicSecretOpenrouterConfiguration;
  /**
  * The default TTL that will be applied for all the leases.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/dynamic_secret_openrouter#default_ttl DynamicSecretOpenrouter#default_ttl}
  */
  readonly defaultTtl: string;
  /**
  * The slug of the environment to create the dynamic secret in.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/dynamic_secret_openrouter#environment_slug DynamicSecretOpenrouter#environment_slug}
  */
  readonly environmentSlug: string;
  /**
  * The maximum limit a TTL can be leased or renewed for.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/dynamic_secret_openrouter#max_ttl DynamicSecretOpenrouter#max_ttl}
  */
  readonly maxTtl?: string;
  /**
  * The metadata associated with this dynamic secret
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/dynamic_secret_openrouter#metadata DynamicSecretOpenrouter#metadata}
  */
  readonly metadata?: DynamicSecretOpenrouterMetadata[] | cdktf.IResolvable;
  /**
  * The name of the dynamic secret.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/dynamic_secret_openrouter#name DynamicSecretOpenrouter#name}
  */
  readonly name: string;
  /**
  * The path to create the dynamic secret in.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/dynamic_secret_openrouter#path DynamicSecretOpenrouter#path}
  */
  readonly path: string;
  /**
  * The slug of the project to create dynamic secret in.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/dynamic_secret_openrouter#project_slug DynamicSecretOpenrouter#project_slug}
  */
  readonly projectSlug: string;
  /**
  * The username template of the dynamic secret
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/dynamic_secret_openrouter#username_template DynamicSecretOpenrouter#username_template}
  */
  readonly usernameTemplate?: string;
}
export interface DynamicSecretOpenrouterConfiguration {
  /**
  * Whether bring-your-own-key usage counts toward the spending limit. Defaults to false.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/dynamic_secret_openrouter#include_byok_in_limit DynamicSecretOpenrouter#include_byok_in_limit}
  */
  readonly includeByokInLimit?: boolean | cdktf.IResolvable;
  /**
  * The spending limit in USD applied to each created API key, as a decimal string such as "2.5". Leave unset for no limit.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/dynamic_secret_openrouter#limit DynamicSecretOpenrouter#limit}
  */
  readonly limit?: string;
  /**
  * How often the spending limit resets. Supported values are daily, weekly and monthly. Leave unset for a limit that never resets.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/dynamic_secret_openrouter#limit_reset DynamicSecretOpenrouter#limit_reset}
  */
  readonly limitReset?: string;
  /**
  * The OpenRouter management API key that creates and deletes the API key of each lease. Infisical never returns it, so changes made outside Terraform aren't detected. It can't be changed while the dynamic secret has active leases, and a new key must belong to the same OpenRouter organization. To keep it out of the Terraform state, use management_key_wo instead. Self-hosted instances need an Infisical release newer than v0.167.10.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/dynamic_secret_openrouter#management_key DynamicSecretOpenrouter#management_key}
  */
  readonly managementKey?: string;
  /**
  * The OpenRouter management API key (write-only). This value is never stored in the Terraform state and can accept ephemeral values. Because it isn't stored, changes to it aren't detected. Increment management_key_wo_version to push a new value. Requires Terraform 1.11 or later.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/dynamic_secret_openrouter#management_key_wo DynamicSecretOpenrouter#management_key_wo}
  */
  readonly managementKeyWo?: string;
  /**
  * The version of the management_key_wo value. Increment this to trigger an update of the management key.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/dynamic_secret_openrouter#management_key_wo_version DynamicSecretOpenrouter#management_key_wo_version}
  */
  readonly managementKeyWoVersion?: number;
  /**
  * The ID of the OpenRouter workspace to create keys in. Defaults to the management key's default workspace.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/dynamic_secret_openrouter#workspace_id DynamicSecretOpenrouter#workspace_id}
  */
  readonly workspaceId?: string;
}

export function dynamicSecretOpenrouterConfigurationToTerraform(struct?: DynamicSecretOpenrouterConfiguration | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    include_byok_in_limit: cdktf.booleanToTerraform(struct!.includeByokInLimit),
    limit: cdktf.stringToTerraform(struct!.limit),
    limit_reset: cdktf.stringToTerraform(struct!.limitReset),
    management_key: cdktf.stringToTerraform(struct!.managementKey),
    management_key_wo: cdktf.stringToTerraform(struct!.managementKeyWo),
    management_key_wo_version: cdktf.numberToTerraform(struct!.managementKeyWoVersion),
    workspace_id: cdktf.stringToTerraform(struct!.workspaceId),
  }
}


export function dynamicSecretOpenrouterConfigurationToHclTerraform(struct?: DynamicSecretOpenrouterConfiguration | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    include_byok_in_limit: {
      value: cdktf.booleanToHclTerraform(struct!.includeByokInLimit),
      isBlock: false,
      type: "simple",
      storageClassType: "boolean",
    },
    limit: {
      value: cdktf.stringToHclTerraform(struct!.limit),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    limit_reset: {
      value: cdktf.stringToHclTerraform(struct!.limitReset),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    management_key: {
      value: cdktf.stringToHclTerraform(struct!.managementKey),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    management_key_wo: {
      value: cdktf.stringToHclTerraform(struct!.managementKeyWo),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    management_key_wo_version: {
      value: cdktf.numberToHclTerraform(struct!.managementKeyWoVersion),
      isBlock: false,
      type: "simple",
      storageClassType: "number",
    },
    workspace_id: {
      value: cdktf.stringToHclTerraform(struct!.workspaceId),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class DynamicSecretOpenrouterConfigurationOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): DynamicSecretOpenrouterConfiguration | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._includeByokInLimit !== undefined) {
      hasAnyValues = true;
      internalValueResult.includeByokInLimit = this._includeByokInLimit;
    }
    if (this._limit !== undefined) {
      hasAnyValues = true;
      internalValueResult.limit = this._limit;
    }
    if (this._limitReset !== undefined) {
      hasAnyValues = true;
      internalValueResult.limitReset = this._limitReset;
    }
    if (this._managementKey !== undefined) {
      hasAnyValues = true;
      internalValueResult.managementKey = this._managementKey;
    }
    if (this._managementKeyWo !== undefined) {
      hasAnyValues = true;
      internalValueResult.managementKeyWo = this._managementKeyWo;
    }
    if (this._managementKeyWoVersion !== undefined) {
      hasAnyValues = true;
      internalValueResult.managementKeyWoVersion = this._managementKeyWoVersion;
    }
    if (this._workspaceId !== undefined) {
      hasAnyValues = true;
      internalValueResult.workspaceId = this._workspaceId;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: DynamicSecretOpenrouterConfiguration | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._includeByokInLimit = undefined;
      this._limit = undefined;
      this._limitReset = undefined;
      this._managementKey = undefined;
      this._managementKeyWo = undefined;
      this._managementKeyWoVersion = undefined;
      this._workspaceId = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._includeByokInLimit = value.includeByokInLimit;
      this._limit = value.limit;
      this._limitReset = value.limitReset;
      this._managementKey = value.managementKey;
      this._managementKeyWo = value.managementKeyWo;
      this._managementKeyWoVersion = value.managementKeyWoVersion;
      this._workspaceId = value.workspaceId;
    }
  }

  // include_byok_in_limit - computed: true, optional: true, required: false
  private _includeByokInLimit?: boolean | cdktf.IResolvable; 
  public get includeByokInLimit() {
    return this.getBooleanAttribute('include_byok_in_limit');
  }
  public set includeByokInLimit(value: boolean | cdktf.IResolvable) {
    this._includeByokInLimit = value;
  }
  public resetIncludeByokInLimit() {
    this._includeByokInLimit = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get includeByokInLimitInput() {
    return this._includeByokInLimit;
  }

  // limit - computed: false, optional: true, required: false
  private _limit?: string; 
  public get limit() {
    return this.getStringAttribute('limit');
  }
  public set limit(value: string) {
    this._limit = value;
  }
  public resetLimit() {
    this._limit = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get limitInput() {
    return this._limit;
  }

  // limit_reset - computed: false, optional: true, required: false
  private _limitReset?: string; 
  public get limitReset() {
    return this.getStringAttribute('limit_reset');
  }
  public set limitReset(value: string) {
    this._limitReset = value;
  }
  public resetLimitReset() {
    this._limitReset = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get limitResetInput() {
    return this._limitReset;
  }

  // management_key - computed: false, optional: true, required: false
  private _managementKey?: string; 
  public get managementKey() {
    return this.getStringAttribute('management_key');
  }
  public set managementKey(value: string) {
    this._managementKey = value;
  }
  public resetManagementKey() {
    this._managementKey = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get managementKeyInput() {
    return this._managementKey;
  }

  // management_key_wo - computed: false, optional: true, required: false
  private _managementKeyWo?: string; 
  public get managementKeyWo() {
    return this.getStringAttribute('management_key_wo');
  }
  public set managementKeyWo(value: string) {
    this._managementKeyWo = value;
  }
  public resetManagementKeyWo() {
    this._managementKeyWo = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get managementKeyWoInput() {
    return this._managementKeyWo;
  }

  // management_key_wo_version - computed: false, optional: true, required: false
  private _managementKeyWoVersion?: number; 
  public get managementKeyWoVersion() {
    return this.getNumberAttribute('management_key_wo_version');
  }
  public set managementKeyWoVersion(value: number) {
    this._managementKeyWoVersion = value;
  }
  public resetManagementKeyWoVersion() {
    this._managementKeyWoVersion = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get managementKeyWoVersionInput() {
    return this._managementKeyWoVersion;
  }

  // workspace_id - computed: false, optional: true, required: false
  private _workspaceId?: string; 
  public get workspaceId() {
    return this.getStringAttribute('workspace_id');
  }
  public set workspaceId(value: string) {
    this._workspaceId = value;
  }
  public resetWorkspaceId() {
    this._workspaceId = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get workspaceIdInput() {
    return this._workspaceId;
  }
}
export interface DynamicSecretOpenrouterMetadata {
  /**
  * The key of the metadata object
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/dynamic_secret_openrouter#key DynamicSecretOpenrouter#key}
  */
  readonly key: string;
  /**
  * The value of the metadata object
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/dynamic_secret_openrouter#value DynamicSecretOpenrouter#value}
  */
  readonly value: string;
}

export function dynamicSecretOpenrouterMetadataToTerraform(struct?: DynamicSecretOpenrouterMetadata | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    key: cdktf.stringToTerraform(struct!.key),
    value: cdktf.stringToTerraform(struct!.value),
  }
}


export function dynamicSecretOpenrouterMetadataToHclTerraform(struct?: DynamicSecretOpenrouterMetadata | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    key: {
      value: cdktf.stringToHclTerraform(struct!.key),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    value: {
      value: cdktf.stringToHclTerraform(struct!.value),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class DynamicSecretOpenrouterMetadataOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): DynamicSecretOpenrouterMetadata | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._key !== undefined) {
      hasAnyValues = true;
      internalValueResult.key = this._key;
    }
    if (this._value !== undefined) {
      hasAnyValues = true;
      internalValueResult.value = this._value;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: DynamicSecretOpenrouterMetadata | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._key = undefined;
      this._value = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._key = value.key;
      this._value = value.value;
    }
  }

  // key - computed: false, optional: false, required: true
  private _key?: string; 
  public get key() {
    return this.getStringAttribute('key');
  }
  public set key(value: string) {
    this._key = value;
  }
  // Temporarily expose input value. Use with caution.
  public get keyInput() {
    return this._key;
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
}

export class DynamicSecretOpenrouterMetadataList extends cdktf.ComplexList {
  public internalValue? : DynamicSecretOpenrouterMetadata[] | cdktf.IResolvable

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
  public get(index: number): DynamicSecretOpenrouterMetadataOutputReference {
    return new DynamicSecretOpenrouterMetadataOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}

/**
* Represents a {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/dynamic_secret_openrouter infisical_dynamic_secret_openrouter}
*/
export class DynamicSecretOpenrouter extends cdktf.TerraformResource {

  // =================
  // STATIC PROPERTIES
  // =================
  public static readonly tfResourceType = "infisical_dynamic_secret_openrouter";

  // ==============
  // STATIC Methods
  // ==============
  /**
  * Generates CDKTF code for importing a DynamicSecretOpenrouter resource upon running "cdktf plan <stack-name>"
  * @param scope The scope in which to define this construct
  * @param importToId The construct id used in the generated config for the DynamicSecretOpenrouter to import
  * @param importFromId The id of the existing DynamicSecretOpenrouter that should be imported. Refer to the {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/dynamic_secret_openrouter#import import section} in the documentation of this resource for the id to use
  * @param provider? Optional instance of the provider where the DynamicSecretOpenrouter to import is found
  */
  public static generateConfigForImport(scope: Construct, importToId: string, importFromId: string, provider?: cdktf.TerraformProvider) {
        return new cdktf.ImportableResource(scope, importToId, { terraformResourceType: "infisical_dynamic_secret_openrouter", importId: importFromId, provider });
      }

  // ===========
  // INITIALIZER
  // ===========

  /**
  * Create a new {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/dynamic_secret_openrouter infisical_dynamic_secret_openrouter} Resource
  *
  * @param scope The scope in which to define this construct
  * @param id The scoped construct ID. Must be unique amongst siblings in the same scope
  * @param options DynamicSecretOpenrouterConfig
  */
  public constructor(scope: Construct, id: string, config: DynamicSecretOpenrouterConfig) {
    super(scope, id, {
      terraformResourceType: 'infisical_dynamic_secret_openrouter',
      terraformGeneratorMetadata: {
        providerName: 'infisical',
        providerVersion: '0.20.20'
      },
      provider: config.provider,
      dependsOn: config.dependsOn,
      count: config.count,
      lifecycle: config.lifecycle,
      provisioners: config.provisioners,
      connection: config.connection,
      forEach: config.forEach
    });
    this._configuration.internalValue = config.configuration;
    this._defaultTtl = config.defaultTtl;
    this._environmentSlug = config.environmentSlug;
    this._maxTtl = config.maxTtl;
    this._metadata.internalValue = config.metadata;
    this._name = config.name;
    this._path = config.path;
    this._projectSlug = config.projectSlug;
    this._usernameTemplate = config.usernameTemplate;
  }

  // ==========
  // ATTRIBUTES
  // ==========

  // configuration - computed: false, optional: false, required: true
  private _configuration = new DynamicSecretOpenrouterConfigurationOutputReference(this, "configuration");
  public get configuration() {
    return this._configuration;
  }
  public putConfiguration(value: DynamicSecretOpenrouterConfiguration) {
    this._configuration.internalValue = value;
  }
  // Temporarily expose input value. Use with caution.
  public get configurationInput() {
    return this._configuration.internalValue;
  }

  // default_ttl - computed: false, optional: false, required: true
  private _defaultTtl?: string; 
  public get defaultTtl() {
    return this.getStringAttribute('default_ttl');
  }
  public set defaultTtl(value: string) {
    this._defaultTtl = value;
  }
  // Temporarily expose input value. Use with caution.
  public get defaultTtlInput() {
    return this._defaultTtl;
  }

  // environment_slug - computed: false, optional: false, required: true
  private _environmentSlug?: string; 
  public get environmentSlug() {
    return this.getStringAttribute('environment_slug');
  }
  public set environmentSlug(value: string) {
    this._environmentSlug = value;
  }
  // Temporarily expose input value. Use with caution.
  public get environmentSlugInput() {
    return this._environmentSlug;
  }

  // id - computed: true, optional: false, required: false
  public get id() {
    return this.getStringAttribute('id');
  }

  // max_ttl - computed: false, optional: true, required: false
  private _maxTtl?: string; 
  public get maxTtl() {
    return this.getStringAttribute('max_ttl');
  }
  public set maxTtl(value: string) {
    this._maxTtl = value;
  }
  public resetMaxTtl() {
    this._maxTtl = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get maxTtlInput() {
    return this._maxTtl;
  }

  // metadata - computed: false, optional: true, required: false
  private _metadata = new DynamicSecretOpenrouterMetadataList(this, "metadata", true);
  public get metadata() {
    return this._metadata;
  }
  public putMetadata(value: DynamicSecretOpenrouterMetadata[] | cdktf.IResolvable) {
    this._metadata.internalValue = value;
  }
  public resetMetadata() {
    this._metadata.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get metadataInput() {
    return this._metadata.internalValue;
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

  // path - computed: false, optional: false, required: true
  private _path?: string; 
  public get path() {
    return this.getStringAttribute('path');
  }
  public set path(value: string) {
    this._path = value;
  }
  // Temporarily expose input value. Use with caution.
  public get pathInput() {
    return this._path;
  }

  // project_slug - computed: false, optional: false, required: true
  private _projectSlug?: string; 
  public get projectSlug() {
    return this.getStringAttribute('project_slug');
  }
  public set projectSlug(value: string) {
    this._projectSlug = value;
  }
  // Temporarily expose input value. Use with caution.
  public get projectSlugInput() {
    return this._projectSlug;
  }

  // username_template - computed: false, optional: true, required: false
  private _usernameTemplate?: string; 
  public get usernameTemplate() {
    return this.getStringAttribute('username_template');
  }
  public set usernameTemplate(value: string) {
    this._usernameTemplate = value;
  }
  public resetUsernameTemplate() {
    this._usernameTemplate = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get usernameTemplateInput() {
    return this._usernameTemplate;
  }

  // =========
  // SYNTHESIS
  // =========

  protected synthesizeAttributes(): { [name: string]: any } {
    return {
      configuration: dynamicSecretOpenrouterConfigurationToTerraform(this._configuration.internalValue),
      default_ttl: cdktf.stringToTerraform(this._defaultTtl),
      environment_slug: cdktf.stringToTerraform(this._environmentSlug),
      max_ttl: cdktf.stringToTerraform(this._maxTtl),
      metadata: cdktf.listMapper(dynamicSecretOpenrouterMetadataToTerraform, false)(this._metadata.internalValue),
      name: cdktf.stringToTerraform(this._name),
      path: cdktf.stringToTerraform(this._path),
      project_slug: cdktf.stringToTerraform(this._projectSlug),
      username_template: cdktf.stringToTerraform(this._usernameTemplate),
    };
  }

  protected synthesizeHclAttributes(): { [name: string]: any } {
    const attrs = {
      configuration: {
        value: dynamicSecretOpenrouterConfigurationToHclTerraform(this._configuration.internalValue),
        isBlock: true,
        type: "struct",
        storageClassType: "DynamicSecretOpenrouterConfiguration",
      },
      default_ttl: {
        value: cdktf.stringToHclTerraform(this._defaultTtl),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      environment_slug: {
        value: cdktf.stringToHclTerraform(this._environmentSlug),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      max_ttl: {
        value: cdktf.stringToHclTerraform(this._maxTtl),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      metadata: {
        value: cdktf.listMapperHcl(dynamicSecretOpenrouterMetadataToHclTerraform, false)(this._metadata.internalValue),
        isBlock: true,
        type: "set",
        storageClassType: "DynamicSecretOpenrouterMetadataList",
      },
      name: {
        value: cdktf.stringToHclTerraform(this._name),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      path: {
        value: cdktf.stringToHclTerraform(this._path),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      project_slug: {
        value: cdktf.stringToHclTerraform(this._projectSlug),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      username_template: {
        value: cdktf.stringToHclTerraform(this._usernameTemplate),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
    };

    // remove undefined attributes
    return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined ))
  }
}
