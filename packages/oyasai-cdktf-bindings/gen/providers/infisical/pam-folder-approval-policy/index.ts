// https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/pam_folder_approval_policy
// generated from terraform resource schema

import { Construct } from 'constructs';
import * as cdktf from 'cdktf';

// Configuration

export interface PamFolderApprovalPolicyConfig extends cdktf.TerraformMetaArguments {
  /**
  * The users and groups that can approve a request. One approval from any of them grants it, and each is notified of new requests. Each must be a member of the folder.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/pam_folder_approval_policy#approvers PamFolderApprovalPolicy#approvers}
  */
  readonly approvers: PamFolderApprovalPolicyApprovers[] | cdktf.IResolvable;
  /**
  * The users and groups that can break glass: grant themselves access without an approver, on accounts whose template sets `allow_break_glass`. Each must be a member of the folder, and there can be at most 20. Defaults to none.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/pam_folder_approval_policy#bypassers PamFolderApprovalPolicy#bypassers}
  */
  readonly bypassers?: PamFolderApprovalPolicyBypassers[] | cdktf.IResolvable;
  /**
  * Limits on the requests the policy approves.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/pam_folder_approval_policy#constraints PamFolderApprovalPolicy#constraints}
  */
  readonly constraints?: PamFolderApprovalPolicyConstraints;
  /**
  * The ID of the folder the policy covers. Changing it creates a new policy.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/pam_folder_approval_policy#folder_id PamFolderApprovalPolicy#folder_id}
  */
  readonly folderId: string;
}
export interface PamFolderApprovalPolicyApprovers {
  /**
  * The ID of the approver's user or group.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/pam_folder_approval_policy#id PamFolderApprovalPolicy#id}
  *
  * Please be aware that the id field is automatically added to all resources in Terraform providers using a Terraform provider SDK version below 2.
  * If you experience problems setting this value it might not be settable. Please take a look at the provider documentation to ensure it should be settable.
  */
  readonly id: string;
  /**
  * Whether the approver is a `user` or a `group`.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/pam_folder_approval_policy#type PamFolderApprovalPolicy#type}
  */
  readonly type: string;
}

export function pamFolderApprovalPolicyApproversToTerraform(struct?: PamFolderApprovalPolicyApprovers | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    id: cdktf.stringToTerraform(struct!.id),
    type: cdktf.stringToTerraform(struct!.type),
  }
}


export function pamFolderApprovalPolicyApproversToHclTerraform(struct?: PamFolderApprovalPolicyApprovers | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    id: {
      value: cdktf.stringToHclTerraform(struct!.id),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    type: {
      value: cdktf.stringToHclTerraform(struct!.type),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class PamFolderApprovalPolicyApproversOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): PamFolderApprovalPolicyApprovers | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._id !== undefined) {
      hasAnyValues = true;
      internalValueResult.id = this._id;
    }
    if (this._type !== undefined) {
      hasAnyValues = true;
      internalValueResult.type = this._type;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: PamFolderApprovalPolicyApprovers | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._id = undefined;
      this._type = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._id = value.id;
      this._type = value.type;
    }
  }

  // id - computed: false, optional: false, required: true
  private _id?: string; 
  public get id() {
    return this.getStringAttribute('id');
  }
  public set id(value: string) {
    this._id = value;
  }
  // Temporarily expose input value. Use with caution.
  public get idInput() {
    return this._id;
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
}

export class PamFolderApprovalPolicyApproversList extends cdktf.ComplexList {
  public internalValue? : PamFolderApprovalPolicyApprovers[] | cdktf.IResolvable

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
  public get(index: number): PamFolderApprovalPolicyApproversOutputReference {
    return new PamFolderApprovalPolicyApproversOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface PamFolderApprovalPolicyBypassers {
  /**
  * The ID of the bypasser's user or group.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/pam_folder_approval_policy#id PamFolderApprovalPolicy#id}
  *
  * Please be aware that the id field is automatically added to all resources in Terraform providers using a Terraform provider SDK version below 2.
  * If you experience problems setting this value it might not be settable. Please take a look at the provider documentation to ensure it should be settable.
  */
  readonly id: string;
  /**
  * Whether the bypasser is a `user` or a `group`.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/pam_folder_approval_policy#type PamFolderApprovalPolicy#type}
  */
  readonly type: string;
}

export function pamFolderApprovalPolicyBypassersToTerraform(struct?: PamFolderApprovalPolicyBypassers | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    id: cdktf.stringToTerraform(struct!.id),
    type: cdktf.stringToTerraform(struct!.type),
  }
}


export function pamFolderApprovalPolicyBypassersToHclTerraform(struct?: PamFolderApprovalPolicyBypassers | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    id: {
      value: cdktf.stringToHclTerraform(struct!.id),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    type: {
      value: cdktf.stringToHclTerraform(struct!.type),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class PamFolderApprovalPolicyBypassersOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): PamFolderApprovalPolicyBypassers | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._id !== undefined) {
      hasAnyValues = true;
      internalValueResult.id = this._id;
    }
    if (this._type !== undefined) {
      hasAnyValues = true;
      internalValueResult.type = this._type;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: PamFolderApprovalPolicyBypassers | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._id = undefined;
      this._type = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._id = value.id;
      this._type = value.type;
    }
  }

  // id - computed: true, optional: false, required: true
  private _id?: string; 
  public get id() {
    return this.getStringAttribute('id');
  }
  public set id(value: string) {
    this._id = value;
  }
  // Temporarily expose input value. Use with caution.
  public get idInput() {
    return this._id;
  }

  // type - computed: true, optional: false, required: true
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
}

export class PamFolderApprovalPolicyBypassersList extends cdktf.ComplexList {
  public internalValue? : PamFolderApprovalPolicyBypassers[] | cdktf.IResolvable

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
  public get(index: number): PamFolderApprovalPolicyBypassersOutputReference {
    return new PamFolderApprovalPolicyBypassersOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface PamFolderApprovalPolicyConstraintsAccessDuration {
  /**
  * The longest access duration a request can ask for, such as `1h` or `2d`, from 30 seconds to 7 days. Defaults to `7d`.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/pam_folder_approval_policy#max PamFolderApprovalPolicy#max}
  */
  readonly max?: string;
  /**
  * The shortest access duration a request can ask for, such as `1h` or `2d`, from 30 seconds to 7 days. Defaults to `30s`.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/pam_folder_approval_policy#min PamFolderApprovalPolicy#min}
  */
  readonly min?: string;
}

export function pamFolderApprovalPolicyConstraintsAccessDurationToTerraform(struct?: PamFolderApprovalPolicyConstraintsAccessDuration | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    max: cdktf.stringToTerraform(struct!.max),
    min: cdktf.stringToTerraform(struct!.min),
  }
}


export function pamFolderApprovalPolicyConstraintsAccessDurationToHclTerraform(struct?: PamFolderApprovalPolicyConstraintsAccessDuration | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    max: {
      value: cdktf.stringToHclTerraform(struct!.max),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    min: {
      value: cdktf.stringToHclTerraform(struct!.min),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class PamFolderApprovalPolicyConstraintsAccessDurationOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): PamFolderApprovalPolicyConstraintsAccessDuration | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._max !== undefined) {
      hasAnyValues = true;
      internalValueResult.max = this._max;
    }
    if (this._min !== undefined) {
      hasAnyValues = true;
      internalValueResult.min = this._min;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: PamFolderApprovalPolicyConstraintsAccessDuration | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._max = undefined;
      this._min = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._max = value.max;
      this._min = value.min;
    }
  }

  // max - computed: true, optional: true, required: false
  private _max?: string; 
  public get max() {
    return this.getStringAttribute('max');
  }
  public set max(value: string) {
    this._max = value;
  }
  public resetMax() {
    this._max = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get maxInput() {
    return this._max;
  }

  // min - computed: true, optional: true, required: false
  private _min?: string; 
  public get min() {
    return this.getStringAttribute('min');
  }
  public set min(value: string) {
    this._min = value;
  }
  public resetMin() {
    this._min = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get minInput() {
    return this._min;
  }
}
export interface PamFolderApprovalPolicyConstraints {
  /**
  * How long the access a request asks for may last.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/pam_folder_approval_policy#access_duration PamFolderApprovalPolicy#access_duration}
  */
  readonly accessDuration?: PamFolderApprovalPolicyConstraintsAccessDuration;
}

export function pamFolderApprovalPolicyConstraintsToTerraform(struct?: PamFolderApprovalPolicyConstraints | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    access_duration: pamFolderApprovalPolicyConstraintsAccessDurationToTerraform(struct!.accessDuration),
  }
}


export function pamFolderApprovalPolicyConstraintsToHclTerraform(struct?: PamFolderApprovalPolicyConstraints | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    access_duration: {
      value: pamFolderApprovalPolicyConstraintsAccessDurationToHclTerraform(struct!.accessDuration),
      isBlock: true,
      type: "struct",
      storageClassType: "PamFolderApprovalPolicyConstraintsAccessDuration",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class PamFolderApprovalPolicyConstraintsOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): PamFolderApprovalPolicyConstraints | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._accessDuration?.internalValue !== undefined) {
      hasAnyValues = true;
      internalValueResult.accessDuration = this._accessDuration?.internalValue;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: PamFolderApprovalPolicyConstraints | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._accessDuration.internalValue = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._accessDuration.internalValue = value.accessDuration;
    }
  }

  // access_duration - computed: true, optional: true, required: false
  private _accessDuration = new PamFolderApprovalPolicyConstraintsAccessDurationOutputReference(this, "access_duration");
  public get accessDuration() {
    return this._accessDuration;
  }
  public putAccessDuration(value: PamFolderApprovalPolicyConstraintsAccessDuration) {
    this._accessDuration.internalValue = value;
  }
  public resetAccessDuration() {
    this._accessDuration.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get accessDurationInput() {
    return this._accessDuration.internalValue;
  }
}

/**
* Represents a {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/pam_folder_approval_policy infisical_pam_folder_approval_policy}
*/
export class PamFolderApprovalPolicy extends cdktf.TerraformResource {

  // =================
  // STATIC PROPERTIES
  // =================
  public static readonly tfResourceType = "infisical_pam_folder_approval_policy";

  // ==============
  // STATIC Methods
  // ==============
  /**
  * Generates CDKTF code for importing a PamFolderApprovalPolicy resource upon running "cdktf plan <stack-name>"
  * @param scope The scope in which to define this construct
  * @param importToId The construct id used in the generated config for the PamFolderApprovalPolicy to import
  * @param importFromId The id of the existing PamFolderApprovalPolicy that should be imported. Refer to the {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/pam_folder_approval_policy#import import section} in the documentation of this resource for the id to use
  * @param provider? Optional instance of the provider where the PamFolderApprovalPolicy to import is found
  */
  public static generateConfigForImport(scope: Construct, importToId: string, importFromId: string, provider?: cdktf.TerraformProvider) {
        return new cdktf.ImportableResource(scope, importToId, { terraformResourceType: "infisical_pam_folder_approval_policy", importId: importFromId, provider });
      }

  // ===========
  // INITIALIZER
  // ===========

  /**
  * Create a new {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/pam_folder_approval_policy infisical_pam_folder_approval_policy} Resource
  *
  * @param scope The scope in which to define this construct
  * @param id The scoped construct ID. Must be unique amongst siblings in the same scope
  * @param options PamFolderApprovalPolicyConfig
  */
  public constructor(scope: Construct, id: string, config: PamFolderApprovalPolicyConfig) {
    super(scope, id, {
      terraformResourceType: 'infisical_pam_folder_approval_policy',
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
    this._approvers.internalValue = config.approvers;
    this._bypassers.internalValue = config.bypassers;
    this._constraints.internalValue = config.constraints;
    this._folderId = config.folderId;
  }

  // ==========
  // ATTRIBUTES
  // ==========

  // approvers - computed: false, optional: false, required: true
  private _approvers = new PamFolderApprovalPolicyApproversList(this, "approvers", true);
  public get approvers() {
    return this._approvers;
  }
  public putApprovers(value: PamFolderApprovalPolicyApprovers[] | cdktf.IResolvable) {
    this._approvers.internalValue = value;
  }
  // Temporarily expose input value. Use with caution.
  public get approversInput() {
    return this._approvers.internalValue;
  }

  // bypassers - computed: true, optional: true, required: false
  private _bypassers = new PamFolderApprovalPolicyBypassersList(this, "bypassers", true);
  public get bypassers() {
    return this._bypassers;
  }
  public putBypassers(value: PamFolderApprovalPolicyBypassers[] | cdktf.IResolvable) {
    this._bypassers.internalValue = value;
  }
  public resetBypassers() {
    this._bypassers.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get bypassersInput() {
    return this._bypassers.internalValue;
  }

  // constraints - computed: true, optional: true, required: false
  private _constraints = new PamFolderApprovalPolicyConstraintsOutputReference(this, "constraints");
  public get constraints() {
    return this._constraints;
  }
  public putConstraints(value: PamFolderApprovalPolicyConstraints) {
    this._constraints.internalValue = value;
  }
  public resetConstraints() {
    this._constraints.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get constraintsInput() {
    return this._constraints.internalValue;
  }

  // folder_id - computed: false, optional: false, required: true
  private _folderId?: string; 
  public get folderId() {
    return this.getStringAttribute('folder_id');
  }
  public set folderId(value: string) {
    this._folderId = value;
  }
  // Temporarily expose input value. Use with caution.
  public get folderIdInput() {
    return this._folderId;
  }

  // id - computed: true, optional: false, required: false
  public get id() {
    return this.getStringAttribute('id');
  }

  // =========
  // SYNTHESIS
  // =========

  protected synthesizeAttributes(): { [name: string]: any } {
    return {
      approvers: cdktf.listMapper(pamFolderApprovalPolicyApproversToTerraform, false)(this._approvers.internalValue),
      bypassers: cdktf.listMapper(pamFolderApprovalPolicyBypassersToTerraform, false)(this._bypassers.internalValue),
      constraints: pamFolderApprovalPolicyConstraintsToTerraform(this._constraints.internalValue),
      folder_id: cdktf.stringToTerraform(this._folderId),
    };
  }

  protected synthesizeHclAttributes(): { [name: string]: any } {
    const attrs = {
      approvers: {
        value: cdktf.listMapperHcl(pamFolderApprovalPolicyApproversToHclTerraform, false)(this._approvers.internalValue),
        isBlock: true,
        type: "set",
        storageClassType: "PamFolderApprovalPolicyApproversList",
      },
      bypassers: {
        value: cdktf.listMapperHcl(pamFolderApprovalPolicyBypassersToHclTerraform, false)(this._bypassers.internalValue),
        isBlock: true,
        type: "set",
        storageClassType: "PamFolderApprovalPolicyBypassersList",
      },
      constraints: {
        value: pamFolderApprovalPolicyConstraintsToHclTerraform(this._constraints.internalValue),
        isBlock: true,
        type: "struct",
        storageClassType: "PamFolderApprovalPolicyConstraints",
      },
      folder_id: {
        value: cdktf.stringToHclTerraform(this._folderId),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
    };

    // remove undefined attributes
    return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined ))
  }
}
