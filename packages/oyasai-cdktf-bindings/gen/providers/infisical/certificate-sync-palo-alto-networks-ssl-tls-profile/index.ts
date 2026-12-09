// https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile
// generated from terraform resource schema

import { Construct } from 'constructs';
import * as cdktf from 'cdktf';

// Configuration

export interface CertificateSyncPaloAltoNetworksSslTlsProfileConfig extends cdktf.TerraformMetaArguments {
  /**
  * The ID of the Certificate Manager application to create the sync in.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile#application_id CertificateSyncPaloAltoNetworksSslTlsProfile#application_id}
  */
  readonly applicationId: string;
  /**
  * Whether certificates should be automatically synced to the destination when they are added or renewed.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile#auto_sync_enabled CertificateSyncPaloAltoNetworksSslTlsProfile#auto_sync_enabled}
  */
  readonly autoSyncEnabled?: boolean | cdktf.IResolvable;
  /**
  * Which certificate this sync holds. Set `certificate_order_ids` to one certificate order. Leave the block out to manage the certificate outside Terraform, for example in the Infisical UI.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile#certificate_filters CertificateSyncPaloAltoNetworksSslTlsProfile#certificate_filters}
  */
  readonly certificateFilters?: CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFilters;
  /**
  * The ID of the palo-alto-networks Connection to use for syncing.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile#connection_id CertificateSyncPaloAltoNetworksSslTlsProfile#connection_id}
  */
  readonly connectionId: string;
  /**
  * An optional description for the Palo Alto Networks SSL/TLS Profile sync.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile#description CertificateSyncPaloAltoNetworksSslTlsProfile#description}
  */
  readonly description?: string;
  /**
  * The destination configuration for the certificate sync.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile#destination_config CertificateSyncPaloAltoNetworksSslTlsProfile#destination_config}
  */
  readonly destinationConfig: CertificateSyncPaloAltoNetworksSslTlsProfileDestinationConfig;
  /**
  * The name of the Palo Alto Networks SSL/TLS Profile sync to create.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile#name CertificateSyncPaloAltoNetworksSslTlsProfile#name}
  */
  readonly name: string;
  /**
  * Parameters to modify how certificates are synced.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile#sync_options CertificateSyncPaloAltoNetworksSslTlsProfile#sync_options}
  */
  readonly syncOptions: CertificateSyncPaloAltoNetworksSslTlsProfileSyncOptions;
}
export interface CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersMetadata {
  /**
  * The metadata key the certificate must carry.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile#key CertificateSyncPaloAltoNetworksSslTlsProfile#key}
  */
  readonly key: string;
  /**
  * The value the key must have. Leave unset to match any value.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile#value CertificateSyncPaloAltoNetworksSslTlsProfile#value}
  */
  readonly value?: string;
}

export function certificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersMetadataToTerraform(struct?: CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersMetadata | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    key: cdktf.stringToTerraform(struct!.key),
    value: cdktf.stringToTerraform(struct!.value),
  }
}


export function certificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersMetadataToHclTerraform(struct?: CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersMetadata | cdktf.IResolvable): any {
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

export class CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersMetadataOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersMetadata | cdktf.IResolvable | undefined {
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

  public set internalValue(value: CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersMetadata | cdktf.IResolvable | undefined) {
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

  // value - computed: false, optional: true, required: false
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
}

export class CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersMetadataList extends cdktf.ComplexList {
  public internalValue? : CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersMetadata[] | cdktf.IResolvable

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
  public get(index: number): CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersMetadataOutputReference {
    return new CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersMetadataOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFilters {
  /**
  * The certificate order to sync, from the `order_id` attribute of `infisical_cert_manager_certificate`. Set one order. The sync keeps holding the newest renewal of that order.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile#certificate_order_ids CertificateSyncPaloAltoNetworksSslTlsProfile#certificate_order_ids}
  */
  readonly certificateOrderIds?: string[];
  /**
  * Not supported on this sync. Setting it fails the plan.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile#metadata CertificateSyncPaloAltoNetworksSslTlsProfile#metadata}
  */
  readonly metadata?: CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersMetadata[] | cdktf.IResolvable;
  /**
  * Not supported on this sync. Setting it fails the plan.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile#profile_ids CertificateSyncPaloAltoNetworksSslTlsProfile#profile_ids}
  */
  readonly profileIds?: string[];
}

export function certificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersToTerraform(struct?: CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFilters | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    certificate_order_ids: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.certificateOrderIds),
    metadata: cdktf.listMapper(certificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersMetadataToTerraform, false)(struct!.metadata),
    profile_ids: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.profileIds),
  }
}


export function certificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersToHclTerraform(struct?: CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFilters | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    certificate_order_ids: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.certificateOrderIds),
      isBlock: false,
      type: "set",
      storageClassType: "stringList",
    },
    metadata: {
      value: cdktf.listMapperHcl(certificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersMetadataToHclTerraform, false)(struct!.metadata),
      isBlock: true,
      type: "set",
      storageClassType: "CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersMetadataList",
    },
    profile_ids: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.profileIds),
      isBlock: false,
      type: "set",
      storageClassType: "stringList",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFilters | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._certificateOrderIds !== undefined) {
      hasAnyValues = true;
      internalValueResult.certificateOrderIds = this._certificateOrderIds;
    }
    if (this._metadata?.internalValue !== undefined) {
      hasAnyValues = true;
      internalValueResult.metadata = this._metadata?.internalValue;
    }
    if (this._profileIds !== undefined) {
      hasAnyValues = true;
      internalValueResult.profileIds = this._profileIds;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFilters | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._certificateOrderIds = undefined;
      this._metadata.internalValue = undefined;
      this._profileIds = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._certificateOrderIds = value.certificateOrderIds;
      this._metadata.internalValue = value.metadata;
      this._profileIds = value.profileIds;
    }
  }

  // certificate_order_ids - computed: false, optional: true, required: false
  private _certificateOrderIds?: string[]; 
  public get certificateOrderIds() {
    return cdktf.Fn.tolist(this.getListAttribute('certificate_order_ids'));
  }
  public set certificateOrderIds(value: string[]) {
    this._certificateOrderIds = value;
  }
  public resetCertificateOrderIds() {
    this._certificateOrderIds = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get certificateOrderIdsInput() {
    return this._certificateOrderIds;
  }

  // metadata - computed: false, optional: true, required: false
  private _metadata = new CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersMetadataList(this, "metadata", true);
  public get metadata() {
    return this._metadata;
  }
  public putMetadata(value: CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersMetadata[] | cdktf.IResolvable) {
    this._metadata.internalValue = value;
  }
  public resetMetadata() {
    this._metadata.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get metadataInput() {
    return this._metadata.internalValue;
  }

  // profile_ids - computed: false, optional: true, required: false
  private _profileIds?: string[]; 
  public get profileIds() {
    return cdktf.Fn.tolist(this.getListAttribute('profile_ids'));
  }
  public set profileIds(value: string[]) {
    this._profileIds = value;
  }
  public resetProfileIds() {
    this._profileIds = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get profileIdsInput() {
    return this._profileIds;
  }
}
export interface CertificateSyncPaloAltoNetworksSslTlsProfileDestinationConfig {
  /**
  * Whether to push the template to the firewalls in every template stack that contains it after each sync. Applies only when the connection is a Panorama and `template` is set, and the template must then belong to a template stack. Infisical commits the changes on the connected firewall or Panorama either way. Defaults to `true`.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile#push_to_devices CertificateSyncPaloAltoNetworksSslTlsProfile#push_to_devices}
  */
  readonly pushToDevices?: boolean | cdktf.IResolvable;
  /**
  * The name of the SSL/TLS service profile to bind the synced certificate to.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile#ssl_tls_service_profile_name CertificateSyncPaloAltoNetworksSslTlsProfile#ssl_tls_service_profile_name}
  */
  readonly sslTlsServiceProfileName: string;
  /**
  * The virtual system that holds the SSL/TLS service profile, for example `vsys1`. Leave unset when the profile is in the shared scope.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile#ssl_tls_service_profile_vsys CertificateSyncPaloAltoNetworksSslTlsProfile#ssl_tls_service_profile_vsys}
  */
  readonly sslTlsServiceProfileVsys?: string;
  /**
  * The Panorama template to sync certificates to. Required when the connection is a Panorama, and not allowed when it is a firewall.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile#template CertificateSyncPaloAltoNetworksSslTlsProfile#template}
  */
  readonly template?: string;
}

export function certificateSyncPaloAltoNetworksSslTlsProfileDestinationConfigToTerraform(struct?: CertificateSyncPaloAltoNetworksSslTlsProfileDestinationConfig | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    push_to_devices: cdktf.booleanToTerraform(struct!.pushToDevices),
    ssl_tls_service_profile_name: cdktf.stringToTerraform(struct!.sslTlsServiceProfileName),
    ssl_tls_service_profile_vsys: cdktf.stringToTerraform(struct!.sslTlsServiceProfileVsys),
    template: cdktf.stringToTerraform(struct!.template),
  }
}


export function certificateSyncPaloAltoNetworksSslTlsProfileDestinationConfigToHclTerraform(struct?: CertificateSyncPaloAltoNetworksSslTlsProfileDestinationConfig | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    push_to_devices: {
      value: cdktf.booleanToHclTerraform(struct!.pushToDevices),
      isBlock: false,
      type: "simple",
      storageClassType: "boolean",
    },
    ssl_tls_service_profile_name: {
      value: cdktf.stringToHclTerraform(struct!.sslTlsServiceProfileName),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    ssl_tls_service_profile_vsys: {
      value: cdktf.stringToHclTerraform(struct!.sslTlsServiceProfileVsys),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    template: {
      value: cdktf.stringToHclTerraform(struct!.template),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class CertificateSyncPaloAltoNetworksSslTlsProfileDestinationConfigOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): CertificateSyncPaloAltoNetworksSslTlsProfileDestinationConfig | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._pushToDevices !== undefined) {
      hasAnyValues = true;
      internalValueResult.pushToDevices = this._pushToDevices;
    }
    if (this._sslTlsServiceProfileName !== undefined) {
      hasAnyValues = true;
      internalValueResult.sslTlsServiceProfileName = this._sslTlsServiceProfileName;
    }
    if (this._sslTlsServiceProfileVsys !== undefined) {
      hasAnyValues = true;
      internalValueResult.sslTlsServiceProfileVsys = this._sslTlsServiceProfileVsys;
    }
    if (this._template !== undefined) {
      hasAnyValues = true;
      internalValueResult.template = this._template;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: CertificateSyncPaloAltoNetworksSslTlsProfileDestinationConfig | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._pushToDevices = undefined;
      this._sslTlsServiceProfileName = undefined;
      this._sslTlsServiceProfileVsys = undefined;
      this._template = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._pushToDevices = value.pushToDevices;
      this._sslTlsServiceProfileName = value.sslTlsServiceProfileName;
      this._sslTlsServiceProfileVsys = value.sslTlsServiceProfileVsys;
      this._template = value.template;
    }
  }

  // push_to_devices - computed: true, optional: true, required: false
  private _pushToDevices?: boolean | cdktf.IResolvable; 
  public get pushToDevices() {
    return this.getBooleanAttribute('push_to_devices');
  }
  public set pushToDevices(value: boolean | cdktf.IResolvable) {
    this._pushToDevices = value;
  }
  public resetPushToDevices() {
    this._pushToDevices = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get pushToDevicesInput() {
    return this._pushToDevices;
  }

  // ssl_tls_service_profile_name - computed: false, optional: false, required: true
  private _sslTlsServiceProfileName?: string; 
  public get sslTlsServiceProfileName() {
    return this.getStringAttribute('ssl_tls_service_profile_name');
  }
  public set sslTlsServiceProfileName(value: string) {
    this._sslTlsServiceProfileName = value;
  }
  // Temporarily expose input value. Use with caution.
  public get sslTlsServiceProfileNameInput() {
    return this._sslTlsServiceProfileName;
  }

  // ssl_tls_service_profile_vsys - computed: false, optional: true, required: false
  private _sslTlsServiceProfileVsys?: string; 
  public get sslTlsServiceProfileVsys() {
    return this.getStringAttribute('ssl_tls_service_profile_vsys');
  }
  public set sslTlsServiceProfileVsys(value: string) {
    this._sslTlsServiceProfileVsys = value;
  }
  public resetSslTlsServiceProfileVsys() {
    this._sslTlsServiceProfileVsys = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get sslTlsServiceProfileVsysInput() {
    return this._sslTlsServiceProfileVsys;
  }

  // template - computed: false, optional: true, required: false
  private _template?: string; 
  public get template() {
    return this.getStringAttribute('template');
  }
  public set template(value: string) {
    this._template = value;
  }
  public resetTemplate() {
    this._template = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get templateInput() {
    return this._template;
  }
}
export interface CertificateSyncPaloAltoNetworksSslTlsProfileSyncOptions {
  /**
  * Whether Infisical should remove the certificate from PAN-OS when it leaves this sync. If removing the sync's certificate order while this is `true` would leave the SSL/TLS service profile without a certificate, Infisical rejects the apply. To change the profile's certificate, set `certificate_order_ids` to another certificate order instead. Destroying the sync leaves the certificate in place. Defaults to `true`.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile#can_remove_certificates CertificateSyncPaloAltoNetworksSslTlsProfile#can_remove_certificates}
  */
  readonly canRemoveCertificates?: boolean | cdktf.IResolvable;
  /**
  * The naming scheme for synced certificates, which must compile to 1-31 letters, digits, hyphens, or underscores. Available placeholders: {{shortCertificateId}}, {{commonName}} and {{applicationName}}.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile#certificate_name_schema CertificateSyncPaloAltoNetworksSslTlsProfile#certificate_name_schema}
  */
  readonly certificateNameSchema: string;
  /**
  * Has no effect for Palo Alto Networks: the sync always imports the full chain, root CA included. Defaults to `false`.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile#include_root_ca CertificateSyncPaloAltoNetworksSslTlsProfile#include_root_ca}
  */
  readonly includeRootCa?: boolean | cdktf.IResolvable;
  /**
  * Whether a renewed certificate replaces its existing PAN-OS certificate instead of creating a new one. Defaults to `true`.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile#preserve_item_on_renewal CertificateSyncPaloAltoNetworksSslTlsProfile#preserve_item_on_renewal}
  */
  readonly preserveItemOnRenewal?: boolean | cdktf.IResolvable;
}

export function certificateSyncPaloAltoNetworksSslTlsProfileSyncOptionsToTerraform(struct?: CertificateSyncPaloAltoNetworksSslTlsProfileSyncOptions | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    can_remove_certificates: cdktf.booleanToTerraform(struct!.canRemoveCertificates),
    certificate_name_schema: cdktf.stringToTerraform(struct!.certificateNameSchema),
    include_root_ca: cdktf.booleanToTerraform(struct!.includeRootCa),
    preserve_item_on_renewal: cdktf.booleanToTerraform(struct!.preserveItemOnRenewal),
  }
}


export function certificateSyncPaloAltoNetworksSslTlsProfileSyncOptionsToHclTerraform(struct?: CertificateSyncPaloAltoNetworksSslTlsProfileSyncOptions | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    can_remove_certificates: {
      value: cdktf.booleanToHclTerraform(struct!.canRemoveCertificates),
      isBlock: false,
      type: "simple",
      storageClassType: "boolean",
    },
    certificate_name_schema: {
      value: cdktf.stringToHclTerraform(struct!.certificateNameSchema),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    include_root_ca: {
      value: cdktf.booleanToHclTerraform(struct!.includeRootCa),
      isBlock: false,
      type: "simple",
      storageClassType: "boolean",
    },
    preserve_item_on_renewal: {
      value: cdktf.booleanToHclTerraform(struct!.preserveItemOnRenewal),
      isBlock: false,
      type: "simple",
      storageClassType: "boolean",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class CertificateSyncPaloAltoNetworksSslTlsProfileSyncOptionsOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): CertificateSyncPaloAltoNetworksSslTlsProfileSyncOptions | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._canRemoveCertificates !== undefined) {
      hasAnyValues = true;
      internalValueResult.canRemoveCertificates = this._canRemoveCertificates;
    }
    if (this._certificateNameSchema !== undefined) {
      hasAnyValues = true;
      internalValueResult.certificateNameSchema = this._certificateNameSchema;
    }
    if (this._includeRootCa !== undefined) {
      hasAnyValues = true;
      internalValueResult.includeRootCa = this._includeRootCa;
    }
    if (this._preserveItemOnRenewal !== undefined) {
      hasAnyValues = true;
      internalValueResult.preserveItemOnRenewal = this._preserveItemOnRenewal;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: CertificateSyncPaloAltoNetworksSslTlsProfileSyncOptions | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._canRemoveCertificates = undefined;
      this._certificateNameSchema = undefined;
      this._includeRootCa = undefined;
      this._preserveItemOnRenewal = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._canRemoveCertificates = value.canRemoveCertificates;
      this._certificateNameSchema = value.certificateNameSchema;
      this._includeRootCa = value.includeRootCa;
      this._preserveItemOnRenewal = value.preserveItemOnRenewal;
    }
  }

  // can_remove_certificates - computed: true, optional: true, required: false
  private _canRemoveCertificates?: boolean | cdktf.IResolvable; 
  public get canRemoveCertificates() {
    return this.getBooleanAttribute('can_remove_certificates');
  }
  public set canRemoveCertificates(value: boolean | cdktf.IResolvable) {
    this._canRemoveCertificates = value;
  }
  public resetCanRemoveCertificates() {
    this._canRemoveCertificates = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get canRemoveCertificatesInput() {
    return this._canRemoveCertificates;
  }

  // certificate_name_schema - computed: false, optional: false, required: true
  private _certificateNameSchema?: string; 
  public get certificateNameSchema() {
    return this.getStringAttribute('certificate_name_schema');
  }
  public set certificateNameSchema(value: string) {
    this._certificateNameSchema = value;
  }
  // Temporarily expose input value. Use with caution.
  public get certificateNameSchemaInput() {
    return this._certificateNameSchema;
  }

  // include_root_ca - computed: true, optional: true, required: false
  private _includeRootCa?: boolean | cdktf.IResolvable; 
  public get includeRootCa() {
    return this.getBooleanAttribute('include_root_ca');
  }
  public set includeRootCa(value: boolean | cdktf.IResolvable) {
    this._includeRootCa = value;
  }
  public resetIncludeRootCa() {
    this._includeRootCa = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get includeRootCaInput() {
    return this._includeRootCa;
  }

  // preserve_item_on_renewal - computed: true, optional: true, required: false
  private _preserveItemOnRenewal?: boolean | cdktf.IResolvable; 
  public get preserveItemOnRenewal() {
    return this.getBooleanAttribute('preserve_item_on_renewal');
  }
  public set preserveItemOnRenewal(value: boolean | cdktf.IResolvable) {
    this._preserveItemOnRenewal = value;
  }
  public resetPreserveItemOnRenewal() {
    this._preserveItemOnRenewal = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get preserveItemOnRenewalInput() {
    return this._preserveItemOnRenewal;
  }
}

/**
* Represents a {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile infisical_certificate_sync_palo_alto_networks_ssl_tls_profile}
*/
export class CertificateSyncPaloAltoNetworksSslTlsProfile extends cdktf.TerraformResource {

  // =================
  // STATIC PROPERTIES
  // =================
  public static readonly tfResourceType = "infisical_certificate_sync_palo_alto_networks_ssl_tls_profile";

  // ==============
  // STATIC Methods
  // ==============
  /**
  * Generates CDKTF code for importing a CertificateSyncPaloAltoNetworksSslTlsProfile resource upon running "cdktf plan <stack-name>"
  * @param scope The scope in which to define this construct
  * @param importToId The construct id used in the generated config for the CertificateSyncPaloAltoNetworksSslTlsProfile to import
  * @param importFromId The id of the existing CertificateSyncPaloAltoNetworksSslTlsProfile that should be imported. Refer to the {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile#import import section} in the documentation of this resource for the id to use
  * @param provider? Optional instance of the provider where the CertificateSyncPaloAltoNetworksSslTlsProfile to import is found
  */
  public static generateConfigForImport(scope: Construct, importToId: string, importFromId: string, provider?: cdktf.TerraformProvider) {
        return new cdktf.ImportableResource(scope, importToId, { terraformResourceType: "infisical_certificate_sync_palo_alto_networks_ssl_tls_profile", importId: importFromId, provider });
      }

  // ===========
  // INITIALIZER
  // ===========

  /**
  * Create a new {@link https://registry.terraform.io/providers/infisical/infisical/0.20.20/docs/resources/certificate_sync_palo_alto_networks_ssl_tls_profile infisical_certificate_sync_palo_alto_networks_ssl_tls_profile} Resource
  *
  * @param scope The scope in which to define this construct
  * @param id The scoped construct ID. Must be unique amongst siblings in the same scope
  * @param options CertificateSyncPaloAltoNetworksSslTlsProfileConfig
  */
  public constructor(scope: Construct, id: string, config: CertificateSyncPaloAltoNetworksSslTlsProfileConfig) {
    super(scope, id, {
      terraformResourceType: 'infisical_certificate_sync_palo_alto_networks_ssl_tls_profile',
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
    this._applicationId = config.applicationId;
    this._autoSyncEnabled = config.autoSyncEnabled;
    this._certificateFilters.internalValue = config.certificateFilters;
    this._connectionId = config.connectionId;
    this._description = config.description;
    this._destinationConfig.internalValue = config.destinationConfig;
    this._name = config.name;
    this._syncOptions.internalValue = config.syncOptions;
  }

  // ==========
  // ATTRIBUTES
  // ==========

  // application_id - computed: false, optional: false, required: true
  private _applicationId?: string; 
  public get applicationId() {
    return this.getStringAttribute('application_id');
  }
  public set applicationId(value: string) {
    this._applicationId = value;
  }
  // Temporarily expose input value. Use with caution.
  public get applicationIdInput() {
    return this._applicationId;
  }

  // auto_sync_enabled - computed: true, optional: true, required: false
  private _autoSyncEnabled?: boolean | cdktf.IResolvable; 
  public get autoSyncEnabled() {
    return this.getBooleanAttribute('auto_sync_enabled');
  }
  public set autoSyncEnabled(value: boolean | cdktf.IResolvable) {
    this._autoSyncEnabled = value;
  }
  public resetAutoSyncEnabled() {
    this._autoSyncEnabled = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get autoSyncEnabledInput() {
    return this._autoSyncEnabled;
  }

  // certificate_filters - computed: false, optional: true, required: false
  private _certificateFilters = new CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersOutputReference(this, "certificate_filters");
  public get certificateFilters() {
    return this._certificateFilters;
  }
  public putCertificateFilters(value: CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFilters) {
    this._certificateFilters.internalValue = value;
  }
  public resetCertificateFilters() {
    this._certificateFilters.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get certificateFiltersInput() {
    return this._certificateFilters.internalValue;
  }

  // connection_id - computed: false, optional: false, required: true
  private _connectionId?: string; 
  public get connectionId() {
    return this.getStringAttribute('connection_id');
  }
  public set connectionId(value: string) {
    this._connectionId = value;
  }
  // Temporarily expose input value. Use with caution.
  public get connectionIdInput() {
    return this._connectionId;
  }

  // description - computed: false, optional: true, required: false
  private _description?: string; 
  public get description() {
    return this.getStringAttribute('description');
  }
  public set description(value: string) {
    this._description = value;
  }
  public resetDescription() {
    this._description = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get descriptionInput() {
    return this._description;
  }

  // destination_config - computed: false, optional: false, required: true
  private _destinationConfig = new CertificateSyncPaloAltoNetworksSslTlsProfileDestinationConfigOutputReference(this, "destination_config");
  public get destinationConfig() {
    return this._destinationConfig;
  }
  public putDestinationConfig(value: CertificateSyncPaloAltoNetworksSslTlsProfileDestinationConfig) {
    this._destinationConfig.internalValue = value;
  }
  // Temporarily expose input value. Use with caution.
  public get destinationConfigInput() {
    return this._destinationConfig.internalValue;
  }

  // id - computed: true, optional: false, required: false
  public get id() {
    return this.getStringAttribute('id');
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

  // sync_options - computed: false, optional: false, required: true
  private _syncOptions = new CertificateSyncPaloAltoNetworksSslTlsProfileSyncOptionsOutputReference(this, "sync_options");
  public get syncOptions() {
    return this._syncOptions;
  }
  public putSyncOptions(value: CertificateSyncPaloAltoNetworksSslTlsProfileSyncOptions) {
    this._syncOptions.internalValue = value;
  }
  // Temporarily expose input value. Use with caution.
  public get syncOptionsInput() {
    return this._syncOptions.internalValue;
  }

  // =========
  // SYNTHESIS
  // =========

  protected synthesizeAttributes(): { [name: string]: any } {
    return {
      application_id: cdktf.stringToTerraform(this._applicationId),
      auto_sync_enabled: cdktf.booleanToTerraform(this._autoSyncEnabled),
      certificate_filters: certificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersToTerraform(this._certificateFilters.internalValue),
      connection_id: cdktf.stringToTerraform(this._connectionId),
      description: cdktf.stringToTerraform(this._description),
      destination_config: certificateSyncPaloAltoNetworksSslTlsProfileDestinationConfigToTerraform(this._destinationConfig.internalValue),
      name: cdktf.stringToTerraform(this._name),
      sync_options: certificateSyncPaloAltoNetworksSslTlsProfileSyncOptionsToTerraform(this._syncOptions.internalValue),
    };
  }

  protected synthesizeHclAttributes(): { [name: string]: any } {
    const attrs = {
      application_id: {
        value: cdktf.stringToHclTerraform(this._applicationId),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      auto_sync_enabled: {
        value: cdktf.booleanToHclTerraform(this._autoSyncEnabled),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      certificate_filters: {
        value: certificateSyncPaloAltoNetworksSslTlsProfileCertificateFiltersToHclTerraform(this._certificateFilters.internalValue),
        isBlock: true,
        type: "struct",
        storageClassType: "CertificateSyncPaloAltoNetworksSslTlsProfileCertificateFilters",
      },
      connection_id: {
        value: cdktf.stringToHclTerraform(this._connectionId),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      description: {
        value: cdktf.stringToHclTerraform(this._description),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      destination_config: {
        value: certificateSyncPaloAltoNetworksSslTlsProfileDestinationConfigToHclTerraform(this._destinationConfig.internalValue),
        isBlock: true,
        type: "struct",
        storageClassType: "CertificateSyncPaloAltoNetworksSslTlsProfileDestinationConfig",
      },
      name: {
        value: cdktf.stringToHclTerraform(this._name),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      sync_options: {
        value: certificateSyncPaloAltoNetworksSslTlsProfileSyncOptionsToHclTerraform(this._syncOptions.internalValue),
        isBlock: true,
        type: "struct",
        storageClassType: "CertificateSyncPaloAltoNetworksSslTlsProfileSyncOptions",
      },
    };

    // remove undefined attributes
    return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined ))
  }
}
