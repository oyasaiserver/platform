// https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/ip_ranges
// generated from terraform resource schema

import { Construct } from 'constructs';
import * as cdktf from 'cdktf';

// Configuration

export interface DataUptimerobotIpRangesConfig extends cdktf.TerraformMetaArguments {
  /**
  * Optional IP version filter. Valid values are `ipv4` and `ipv6`. Omit to include both versions.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/ip_ranges#ip_versions DataUptimerobotIpRanges#ip_versions}
  */
  readonly ipVersions?: string[];
  /**
  * Optional region filter. Values are matched case-insensitively against API regions such as `NORTH-AMERICA`, `EUROPE`, `ASIA`, and `OCEANIA`. Omit to include all regions.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/ip_ranges#regions DataUptimerobotIpRanges#regions}
  */
  readonly regions?: string[];
  /**
  * Optional service filter. The current API returns `checker` entries. Omit to include all services.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/ip_ranges#services DataUptimerobotIpRanges#services}
  */
  readonly services?: string[];
}
export interface DataUptimerobotIpRangesPrefixes {
}

export function dataUptimerobotIpRangesPrefixesToTerraform(struct?: DataUptimerobotIpRangesPrefixes): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
  }
}


export function dataUptimerobotIpRangesPrefixesToHclTerraform(struct?: DataUptimerobotIpRangesPrefixes): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
  };
  return attrs;
}

export class DataUptimerobotIpRangesPrefixesOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  * @param complexObjectIndex the index of this item in the list
  * @param complexObjectIsFromSet whether the list is wrapping a set (will add tolist() to be able to access an item via an index)
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string, complexObjectIndex: number, complexObjectIsFromSet: boolean) {
    super(terraformResource, terraformAttribute, complexObjectIsFromSet, complexObjectIndex);
  }

  public get internalValue(): DataUptimerobotIpRangesPrefixes | undefined {
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: DataUptimerobotIpRangesPrefixes | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
    }
  }

  // cidr - computed: true, optional: false, required: false
  public get cidr() {
    return this.getStringAttribute('cidr');
  }

  // ip_prefix - computed: true, optional: false, required: false
  public get ipPrefix() {
    return this.getStringAttribute('ip_prefix');
  }

  // ip_version - computed: true, optional: false, required: false
  public get ipVersion() {
    return this.getStringAttribute('ip_version');
  }

  // ipv6_prefix - computed: true, optional: false, required: false
  public get ipv6Prefix() {
    return this.getStringAttribute('ipv6_prefix');
  }

  // region - computed: true, optional: false, required: false
  public get region() {
    return this.getStringAttribute('region');
  }

  // service - computed: true, optional: false, required: false
  public get service() {
    return this.getStringAttribute('service');
  }
}

export class DataUptimerobotIpRangesPrefixesList extends cdktf.ComplexList {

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
  public get(index: number): DataUptimerobotIpRangesPrefixesOutputReference {
    return new DataUptimerobotIpRangesPrefixesOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}

/**
* Represents a {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/ip_ranges uptimerobot_ip_ranges}
*/
export class DataUptimerobotIpRanges extends cdktf.TerraformDataSource {

  // =================
  // STATIC PROPERTIES
  // =================
  public static readonly tfResourceType = "uptimerobot_ip_ranges";

  // ==============
  // STATIC Methods
  // ==============
  /**
  * Generates CDKTF code for importing a DataUptimerobotIpRanges resource upon running "cdktf plan <stack-name>"
  * @param scope The scope in which to define this construct
  * @param importToId The construct id used in the generated config for the DataUptimerobotIpRanges to import
  * @param importFromId The id of the existing DataUptimerobotIpRanges that should be imported. Refer to the {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/ip_ranges#import import section} in the documentation of this resource for the id to use
  * @param provider? Optional instance of the provider where the DataUptimerobotIpRanges to import is found
  */
  public static generateConfigForImport(scope: Construct, importToId: string, importFromId: string, provider?: cdktf.TerraformProvider) {
        return new cdktf.ImportableResource(scope, importToId, { terraformResourceType: "uptimerobot_ip_ranges", importId: importFromId, provider });
      }

  // ===========
  // INITIALIZER
  // ===========

  /**
  * Create a new {@link https://registry.terraform.io/providers/uptimerobot/uptimerobot/1.16.0/docs/data-sources/ip_ranges uptimerobot_ip_ranges} Data Source
  *
  * @param scope The scope in which to define this construct
  * @param id The scoped construct ID. Must be unique amongst siblings in the same scope
  * @param options DataUptimerobotIpRangesConfig = {}
  */
  public constructor(scope: Construct, id: string, config: DataUptimerobotIpRangesConfig = {}) {
    super(scope, id, {
      terraformResourceType: 'uptimerobot_ip_ranges',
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
    this._ipVersions = config.ipVersions;
    this._regions = config.regions;
    this._services = config.services;
  }

  // ==========
  // ATTRIBUTES
  // ==========

  // all_prefixes - computed: true, optional: false, required: false
  public get allPrefixes() {
    return this.getListAttribute('all_prefixes');
  }

  // create_date - computed: true, optional: false, required: false
  public get createDate() {
    return this.getStringAttribute('create_date');
  }

  // ip_versions - computed: false, optional: true, required: false
  private _ipVersions?: string[]; 
  public get ipVersions() {
    return cdktf.Fn.tolist(this.getListAttribute('ip_versions'));
  }
  public set ipVersions(value: string[]) {
    this._ipVersions = value;
  }
  public resetIpVersions() {
    this._ipVersions = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get ipVersionsInput() {
    return this._ipVersions;
  }

  // ipv4_prefixes - computed: true, optional: false, required: false
  public get ipv4Prefixes() {
    return this.getListAttribute('ipv4_prefixes');
  }

  // ipv6_prefixes - computed: true, optional: false, required: false
  public get ipv6Prefixes() {
    return this.getListAttribute('ipv6_prefixes');
  }

  // prefixes - computed: true, optional: false, required: false
  private _prefixes = new DataUptimerobotIpRangesPrefixesList(this, "prefixes", false);
  public get prefixes() {
    return this._prefixes;
  }

  // regions - computed: false, optional: true, required: false
  private _regions?: string[]; 
  public get regions() {
    return cdktf.Fn.tolist(this.getListAttribute('regions'));
  }
  public set regions(value: string[]) {
    this._regions = value;
  }
  public resetRegions() {
    this._regions = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get regionsInput() {
    return this._regions;
  }

  // services - computed: false, optional: true, required: false
  private _services?: string[]; 
  public get services() {
    return cdktf.Fn.tolist(this.getListAttribute('services'));
  }
  public set services(value: string[]) {
    this._services = value;
  }
  public resetServices() {
    this._services = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get servicesInput() {
    return this._services;
  }

  // sync_token - computed: true, optional: false, required: false
  public get syncToken() {
    return this.getStringAttribute('sync_token');
  }

  // =========
  // SYNTHESIS
  // =========

  protected synthesizeAttributes(): { [name: string]: any } {
    return {
      ip_versions: cdktf.listMapper(cdktf.stringToTerraform, false)(this._ipVersions),
      regions: cdktf.listMapper(cdktf.stringToTerraform, false)(this._regions),
      services: cdktf.listMapper(cdktf.stringToTerraform, false)(this._services),
    };
  }

  protected synthesizeHclAttributes(): { [name: string]: any } {
    const attrs = {
      ip_versions: {
        value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(this._ipVersions),
        isBlock: false,
        type: "set",
        storageClassType: "stringList",
      },
      regions: {
        value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(this._regions),
        isBlock: false,
        type: "set",
        storageClassType: "stringList",
      },
      services: {
        value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(this._services),
        isBlock: false,
        type: "set",
        storageClassType: "stringList",
      },
    };

    // remove undefined attributes
    return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined ))
  }
}
