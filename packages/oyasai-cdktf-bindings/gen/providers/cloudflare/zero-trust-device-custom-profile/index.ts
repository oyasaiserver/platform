// https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile
// generated from terraform resource schema

import { Construct } from 'constructs';
import * as cdktf from 'cdktf';

// Configuration

export interface ZeroTrustDeviceCustomProfileConfig extends cdktf.TerraformMetaArguments {
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#account_id ZeroTrustDeviceCustomProfile#account_id}
  */
  readonly accountId: string;
  /**
  * Whether to allow the user to switch WARP between modes.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#allow_mode_switch ZeroTrustDeviceCustomProfile#allow_mode_switch}
  */
  readonly allowModeSwitch?: boolean | cdktf.IResolvable;
  /**
  * Whether to receive update notifications when a new version of the client is available.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#allow_updates ZeroTrustDeviceCustomProfile#allow_updates}
  */
  readonly allowUpdates?: boolean | cdktf.IResolvable;
  /**
  * Whether to allow devices to leave the organization.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#allowed_to_leave ZeroTrustDeviceCustomProfile#allowed_to_leave}
  */
  readonly allowedToLeave?: boolean | cdktf.IResolvable;
  /**
  * Deprecated and unused. This field is ignored by the server.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#always_exclude ZeroTrustDeviceCustomProfile#always_exclude}
  */
  readonly alwaysExclude?: { [key: string]: string }[] | cdktf.IResolvable;
  /**
  * Deprecated and unused. This field is ignored by the server.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#always_include ZeroTrustDeviceCustomProfile#always_include}
  */
  readonly alwaysInclude?: { [key: string]: string }[] | cdktf.IResolvable;
  /**
  * The amount of time in seconds to reconnect after having been disabled.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#auto_connect ZeroTrustDeviceCustomProfile#auto_connect}
  */
  readonly autoConnect?: number;
  /**
  * Browser extension proxy settings. Required when profile_type is browser_extension and invalid for WARP profiles.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#browser_extension_config ZeroTrustDeviceCustomProfile#browser_extension_config}
  */
  readonly browserExtensionConfig?: ZeroTrustDeviceCustomProfileBrowserExtensionConfig;
  /**
  * Turn on the captive portal after the specified amount of time.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#captive_portal ZeroTrustDeviceCustomProfile#captive_portal}
  */
  readonly captivePortal?: number;
  /**
  * A description of the policy.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#description ZeroTrustDeviceCustomProfile#description}
  */
  readonly description?: string;
  /**
  * If the `dns_server` field of a fallback domain is not present, the client will fall back to a best guess of the default/system DNS resolvers unless this policy option is set to `true`.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#disable_auto_fallback ZeroTrustDeviceCustomProfile#disable_auto_fallback}
  */
  readonly disableAutoFallback?: boolean | cdktf.IResolvable;
  /**
  * List of DNS search suffixes to apply to clients. Suffixes are evaluated in order. Use an empty array to clear.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#dns_search_suffixes ZeroTrustDeviceCustomProfile#dns_search_suffixes}
  */
  readonly dnsSearchSuffixes?: ZeroTrustDeviceCustomProfileDnsSearchSuffixes[] | cdktf.IResolvable;
  /**
  * Determines whether the WARP client can silently reauthenticate the user with device credentials (Microsoft Entra) instead of prompting for browser-based reauthentication.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#enable_device_credential_authentication ZeroTrustDeviceCustomProfile#enable_device_credential_authentication}
  */
  readonly enableDeviceCredentialAuthentication?: boolean | cdktf.IResolvable;
  /**
  * Determines whether NetBIOS over TCP/IP (NetBT) is enabled on the WARP tunnel interface. (Windows only). NetBT is disabled by default for security reasons.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#enable_netbt ZeroTrustDeviceCustomProfile#enable_netbt}
  */
  readonly enableNetbt?: boolean | cdktf.IResolvable;
  /**
  * Whether the policy will be applied to matching devices.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#enabled ZeroTrustDeviceCustomProfile#enabled}
  */
  readonly enabled?: boolean | cdktf.IResolvable;
  /**
  * List of routes excluded in the WARP client's tunnel. Both 'exclude' and 'include' cannot be set in the same request.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#exclude ZeroTrustDeviceCustomProfile#exclude}
  */
  readonly exclude?: ZeroTrustDeviceCustomProfileExclude[] | cdktf.IResolvable;
  /**
  * Whether to add Microsoft IPs to Split Tunnel exclusions.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#exclude_office_ips ZeroTrustDeviceCustomProfile#exclude_office_ips}
  */
  readonly excludeOfficeIps?: boolean | cdktf.IResolvable;
  /**
  * Global Acceleration settings for China. When configured, WARP clients connect to the Global Accelerator addresses instead of the default ones. Please contact your account representative to enable this feature on your account. See https://developers.cloudflare.com/china-network/concepts/global-acceleration/.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#global_acceleration ZeroTrustDeviceCustomProfile#global_acceleration}
  */
  readonly globalAcceleration?: ZeroTrustDeviceCustomProfileGlobalAcceleration;
  /**
  * List of routes included in the WARP client's tunnel. Both 'exclude' and 'include' cannot be set in the same request.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#include ZeroTrustDeviceCustomProfile#include}
  */
  readonly include?: ZeroTrustDeviceCustomProfileInclude[] | cdktf.IResolvable;
  /**
  * The amount of time in minutes a user is allowed access to their LAN. A value of 0 will allow LAN access until the next WARP reconnection, such as a reboot or a laptop waking from sleep. Set to null to unset.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#lan_allow_minutes ZeroTrustDeviceCustomProfile#lan_allow_minutes}
  */
  readonly lanAllowMinutes?: number;
  /**
  * The size of the subnet for the local access network. Set to null to unset.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#lan_allow_subnet_size ZeroTrustDeviceCustomProfile#lan_allow_subnet_size}
  */
  readonly lanAllowSubnetSize?: number;
  /**
  * The wirefilter expression to match devices. Available values: "identity.email", "identity.groups.id", "identity.groups.name", "identity.groups.email", "identity.service_token_uuid", "identity.saml_attributes", "network", "os.name", "os.version", "device.tags".
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#match ZeroTrustDeviceCustomProfile#match}
  */
  readonly match?: string;
  /**
  * The name of the device settings profile.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#name ZeroTrustDeviceCustomProfile#name}
  */
  readonly name: string;
  /**
  * The precedence of the policy. Lower values indicate higher precedence. Policies will be evaluated in ascending order of this field.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#precedence ZeroTrustDeviceCustomProfile#precedence}
  */
  readonly precedence?: number;
  /**
  * The client type to which the device settings profile applies. This field is set when the profile is created, cannot be changed, and is ignored on updates.
  * Available values: "warp", "browser_extension".
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#profile_type ZeroTrustDeviceCustomProfile#profile_type}
  */
  readonly profileType?: string;
  /**
  * Determines if the operating system will register WARP's local interface IP with your on-premises DNS server.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#register_interface_ip_with_dns ZeroTrustDeviceCustomProfile#register_interface_ip_with_dns}
  */
  readonly registerInterfaceIpWithDns?: boolean | cdktf.IResolvable;
  /**
  * Determines whether the WARP client indicates to SCCM that it is inside a VPN boundary. (Windows only).
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#sccm_vpn_boundary_support ZeroTrustDeviceCustomProfile#sccm_vpn_boundary_support}
  */
  readonly sccmVpnBoundarySupport?: boolean | cdktf.IResolvable;
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#service_mode_v2 ZeroTrustDeviceCustomProfile#service_mode_v2}
  */
  readonly serviceModeV2?: ZeroTrustDeviceCustomProfileServiceModeV2;
  /**
  * Deprecated and unused. This field is ignored by the server.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#speed_test_settings ZeroTrustDeviceCustomProfile#speed_test_settings}
  */
  readonly speedTestSettings?: { [key: string]: string };
  /**
  * The URL to launch when the Send Feedback button is clicked.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#support_url ZeroTrustDeviceCustomProfile#support_url}
  */
  readonly supportUrl?: string;
  /**
  * Whether to allow the user to turn off the WARP switch and disconnect the client.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#switch_locked ZeroTrustDeviceCustomProfile#switch_locked}
  */
  readonly switchLocked?: boolean | cdktf.IResolvable;
  /**
  * Determines which tunnel protocol to use.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#tunnel_protocol ZeroTrustDeviceCustomProfile#tunnel_protocol}
  */
  readonly tunnelProtocol?: string;
  /**
  * Determines whether uninstalling the WARP client requires an override code. (Windows only).
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#uninstall_protection ZeroTrustDeviceCustomProfile#uninstall_protection}
  */
  readonly uninstallProtection?: boolean | cdktf.IResolvable;
  /**
  * Virtual network access settings for the device.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#virtual_networks ZeroTrustDeviceCustomProfile#virtual_networks}
  */
  readonly virtualNetworks?: ZeroTrustDeviceCustomProfileVirtualNetworks;
}
export interface ZeroTrustDeviceCustomProfileBrowserExtensionConfig {
  /**
  * Whether the user may disable the browser extension proxy.
  * Available values: "unlocked", "locked".
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#proxy_control ZeroTrustDeviceCustomProfile#proxy_control}
  */
  readonly proxyControl: string;
  /**
  * Whether the browser extension proxy is active.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#proxy_enabled ZeroTrustDeviceCustomProfile#proxy_enabled}
  */
  readonly proxyEnabled: boolean | cdktf.IResolvable;
}

export function zeroTrustDeviceCustomProfileBrowserExtensionConfigToTerraform(struct?: ZeroTrustDeviceCustomProfileBrowserExtensionConfig | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    proxy_control: cdktf.stringToTerraform(struct!.proxyControl),
    proxy_enabled: cdktf.booleanToTerraform(struct!.proxyEnabled),
  }
}


export function zeroTrustDeviceCustomProfileBrowserExtensionConfigToHclTerraform(struct?: ZeroTrustDeviceCustomProfileBrowserExtensionConfig | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    proxy_control: {
      value: cdktf.stringToHclTerraform(struct!.proxyControl),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    proxy_enabled: {
      value: cdktf.booleanToHclTerraform(struct!.proxyEnabled),
      isBlock: false,
      type: "simple",
      storageClassType: "boolean",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class ZeroTrustDeviceCustomProfileBrowserExtensionConfigOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): ZeroTrustDeviceCustomProfileBrowserExtensionConfig | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._proxyControl !== undefined) {
      hasAnyValues = true;
      internalValueResult.proxyControl = this._proxyControl;
    }
    if (this._proxyEnabled !== undefined) {
      hasAnyValues = true;
      internalValueResult.proxyEnabled = this._proxyEnabled;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: ZeroTrustDeviceCustomProfileBrowserExtensionConfig | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._proxyControl = undefined;
      this._proxyEnabled = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._proxyControl = value.proxyControl;
      this._proxyEnabled = value.proxyEnabled;
    }
  }

  // proxy_control - computed: false, optional: false, required: true
  private _proxyControl?: string; 
  public get proxyControl() {
    return this.getStringAttribute('proxy_control');
  }
  public set proxyControl(value: string) {
    this._proxyControl = value;
  }
  // Temporarily expose input value. Use with caution.
  public get proxyControlInput() {
    return this._proxyControl;
  }

  // proxy_enabled - computed: false, optional: false, required: true
  private _proxyEnabled?: boolean | cdktf.IResolvable; 
  public get proxyEnabled() {
    return this.getBooleanAttribute('proxy_enabled');
  }
  public set proxyEnabled(value: boolean | cdktf.IResolvable) {
    this._proxyEnabled = value;
  }
  // Temporarily expose input value. Use with caution.
  public get proxyEnabledInput() {
    return this._proxyEnabled;
  }
}
export interface ZeroTrustDeviceCustomProfileDnsSearchSuffixes {
  /**
  * A description of the DNS search suffix.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#description ZeroTrustDeviceCustomProfile#description}
  */
  readonly description?: string;
  /**
  * The DNS search suffix to append when resolving short hostnames.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#suffix ZeroTrustDeviceCustomProfile#suffix}
  */
  readonly suffix: string;
}

export function zeroTrustDeviceCustomProfileDnsSearchSuffixesToTerraform(struct?: ZeroTrustDeviceCustomProfileDnsSearchSuffixes | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    description: cdktf.stringToTerraform(struct!.description),
    suffix: cdktf.stringToTerraform(struct!.suffix),
  }
}


export function zeroTrustDeviceCustomProfileDnsSearchSuffixesToHclTerraform(struct?: ZeroTrustDeviceCustomProfileDnsSearchSuffixes | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    description: {
      value: cdktf.stringToHclTerraform(struct!.description),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    suffix: {
      value: cdktf.stringToHclTerraform(struct!.suffix),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class ZeroTrustDeviceCustomProfileDnsSearchSuffixesOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): ZeroTrustDeviceCustomProfileDnsSearchSuffixes | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._description !== undefined) {
      hasAnyValues = true;
      internalValueResult.description = this._description;
    }
    if (this._suffix !== undefined) {
      hasAnyValues = true;
      internalValueResult.suffix = this._suffix;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: ZeroTrustDeviceCustomProfileDnsSearchSuffixes | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._description = undefined;
      this._suffix = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._description = value.description;
      this._suffix = value.suffix;
    }
  }

  // description - computed: true, optional: true, required: false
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

  // suffix - computed: true, optional: false, required: true
  private _suffix?: string; 
  public get suffix() {
    return this.getStringAttribute('suffix');
  }
  public set suffix(value: string) {
    this._suffix = value;
  }
  // Temporarily expose input value. Use with caution.
  public get suffixInput() {
    return this._suffix;
  }
}

export class ZeroTrustDeviceCustomProfileDnsSearchSuffixesList extends cdktf.ComplexList {
  public internalValue? : ZeroTrustDeviceCustomProfileDnsSearchSuffixes[] | cdktf.IResolvable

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
  public get(index: number): ZeroTrustDeviceCustomProfileDnsSearchSuffixesOutputReference {
    return new ZeroTrustDeviceCustomProfileDnsSearchSuffixesOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface ZeroTrustDeviceCustomProfileExclude {
  /**
  * The address in CIDR format to exclude from the tunnel. If `address` is present, `host` must not be present.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#address ZeroTrustDeviceCustomProfile#address}
  */
  readonly address?: string;
  /**
  * A description of the Split Tunnel item, displayed in the client UI.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#description ZeroTrustDeviceCustomProfile#description}
  */
  readonly description?: string;
  /**
  * The domain name to exclude from the tunnel. If `host` is present, `address` must not be present.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#host ZeroTrustDeviceCustomProfile#host}
  */
  readonly host?: string;
}

export function zeroTrustDeviceCustomProfileExcludeToTerraform(struct?: ZeroTrustDeviceCustomProfileExclude | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    address: cdktf.stringToTerraform(struct!.address),
    description: cdktf.stringToTerraform(struct!.description),
    host: cdktf.stringToTerraform(struct!.host),
  }
}


export function zeroTrustDeviceCustomProfileExcludeToHclTerraform(struct?: ZeroTrustDeviceCustomProfileExclude | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    address: {
      value: cdktf.stringToHclTerraform(struct!.address),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    description: {
      value: cdktf.stringToHclTerraform(struct!.description),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    host: {
      value: cdktf.stringToHclTerraform(struct!.host),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class ZeroTrustDeviceCustomProfileExcludeOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): ZeroTrustDeviceCustomProfileExclude | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._address !== undefined) {
      hasAnyValues = true;
      internalValueResult.address = this._address;
    }
    if (this._description !== undefined) {
      hasAnyValues = true;
      internalValueResult.description = this._description;
    }
    if (this._host !== undefined) {
      hasAnyValues = true;
      internalValueResult.host = this._host;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: ZeroTrustDeviceCustomProfileExclude | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._address = undefined;
      this._description = undefined;
      this._host = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._address = value.address;
      this._description = value.description;
      this._host = value.host;
    }
  }

  // address - computed: true, optional: true, required: false
  private _address?: string; 
  public get address() {
    return this.getStringAttribute('address');
  }
  public set address(value: string) {
    this._address = value;
  }
  public resetAddress() {
    this._address = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get addressInput() {
    return this._address;
  }

  // description - computed: true, optional: true, required: false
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

  // host - computed: true, optional: true, required: false
  private _host?: string; 
  public get host() {
    return this.getStringAttribute('host');
  }
  public set host(value: string) {
    this._host = value;
  }
  public resetHost() {
    this._host = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get hostInput() {
    return this._host;
  }
}

export class ZeroTrustDeviceCustomProfileExcludeList extends cdktf.ComplexList {
  public internalValue? : ZeroTrustDeviceCustomProfileExclude[] | cdktf.IResolvable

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
  public get(index: number): ZeroTrustDeviceCustomProfileExcludeOutputReference {
    return new ZeroTrustDeviceCustomProfileExcludeOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface ZeroTrustDeviceCustomProfileFallbackDomains {
}

export function zeroTrustDeviceCustomProfileFallbackDomainsToTerraform(struct?: ZeroTrustDeviceCustomProfileFallbackDomains): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
  }
}


export function zeroTrustDeviceCustomProfileFallbackDomainsToHclTerraform(struct?: ZeroTrustDeviceCustomProfileFallbackDomains): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
  };
  return attrs;
}

export class ZeroTrustDeviceCustomProfileFallbackDomainsOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): ZeroTrustDeviceCustomProfileFallbackDomains | undefined {
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: ZeroTrustDeviceCustomProfileFallbackDomains | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
    }
  }

  // description - computed: true, optional: false, required: false
  public get description() {
    return this.getStringAttribute('description');
  }

  // dns_server - computed: true, optional: false, required: false
  public get dnsServer() {
    return this.getListAttribute('dns_server');
  }

  // suffix - computed: true, optional: false, required: false
  public get suffix() {
    return this.getStringAttribute('suffix');
  }
}

export class ZeroTrustDeviceCustomProfileFallbackDomainsList extends cdktf.ComplexList {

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
  public get(index: number): ZeroTrustDeviceCustomProfileFallbackDomainsOutputReference {
    return new ZeroTrustDeviceCustomProfileFallbackDomainsOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface ZeroTrustDeviceCustomProfileGlobalAcceleration {
  /**
  * Whether WARP users may manually override the automatic Global Acceleration decision. Defaults to true when not provided.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#allow_manual_override ZeroTrustDeviceCustomProfile#allow_manual_override}
  */
  readonly allowManualOverride?: boolean | cdktf.IResolvable;
  /**
  * IP:port entries for the API endpoints.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#api_endpoints ZeroTrustDeviceCustomProfile#api_endpoints}
  */
  readonly apiEndpoints: string[];
  /**
  * Automatically switch Global Acceleration regions based on device location. Defaults to false when not provided.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#autoswitch ZeroTrustDeviceCustomProfile#autoswitch}
  */
  readonly autoswitch?: boolean | cdktf.IResolvable;
  /**
  * Global acceleration settings are used only when "enabled".
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#enabled ZeroTrustDeviceCustomProfile#enabled}
  */
  readonly enabled: boolean | cdktf.IResolvable;
  /**
  * IP:port entries for the MASQUE tunnel endpoints. Either wireguard_endpoints or masque_endpoints must be provided.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#masque_endpoints ZeroTrustDeviceCustomProfile#masque_endpoints}
  */
  readonly masqueEndpoints: string[];
  /**
  * IP:port entries for the WireGuard tunnel endpoints. Either wireguard_endpoints or masque_endpoints must be provided.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#wireguard_endpoints ZeroTrustDeviceCustomProfile#wireguard_endpoints}
  */
  readonly wireguardEndpoints: string[];
}

export function zeroTrustDeviceCustomProfileGlobalAccelerationToTerraform(struct?: ZeroTrustDeviceCustomProfileGlobalAcceleration | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    allow_manual_override: cdktf.booleanToTerraform(struct!.allowManualOverride),
    api_endpoints: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.apiEndpoints),
    autoswitch: cdktf.booleanToTerraform(struct!.autoswitch),
    enabled: cdktf.booleanToTerraform(struct!.enabled),
    masque_endpoints: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.masqueEndpoints),
    wireguard_endpoints: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.wireguardEndpoints),
  }
}


export function zeroTrustDeviceCustomProfileGlobalAccelerationToHclTerraform(struct?: ZeroTrustDeviceCustomProfileGlobalAcceleration | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    allow_manual_override: {
      value: cdktf.booleanToHclTerraform(struct!.allowManualOverride),
      isBlock: false,
      type: "simple",
      storageClassType: "boolean",
    },
    api_endpoints: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.apiEndpoints),
      isBlock: false,
      type: "list",
      storageClassType: "stringList",
    },
    autoswitch: {
      value: cdktf.booleanToHclTerraform(struct!.autoswitch),
      isBlock: false,
      type: "simple",
      storageClassType: "boolean",
    },
    enabled: {
      value: cdktf.booleanToHclTerraform(struct!.enabled),
      isBlock: false,
      type: "simple",
      storageClassType: "boolean",
    },
    masque_endpoints: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.masqueEndpoints),
      isBlock: false,
      type: "list",
      storageClassType: "stringList",
    },
    wireguard_endpoints: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.wireguardEndpoints),
      isBlock: false,
      type: "list",
      storageClassType: "stringList",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class ZeroTrustDeviceCustomProfileGlobalAccelerationOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): ZeroTrustDeviceCustomProfileGlobalAcceleration | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._allowManualOverride !== undefined) {
      hasAnyValues = true;
      internalValueResult.allowManualOverride = this._allowManualOverride;
    }
    if (this._apiEndpoints !== undefined) {
      hasAnyValues = true;
      internalValueResult.apiEndpoints = this._apiEndpoints;
    }
    if (this._autoswitch !== undefined) {
      hasAnyValues = true;
      internalValueResult.autoswitch = this._autoswitch;
    }
    if (this._enabled !== undefined) {
      hasAnyValues = true;
      internalValueResult.enabled = this._enabled;
    }
    if (this._masqueEndpoints !== undefined) {
      hasAnyValues = true;
      internalValueResult.masqueEndpoints = this._masqueEndpoints;
    }
    if (this._wireguardEndpoints !== undefined) {
      hasAnyValues = true;
      internalValueResult.wireguardEndpoints = this._wireguardEndpoints;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: ZeroTrustDeviceCustomProfileGlobalAcceleration | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._allowManualOverride = undefined;
      this._apiEndpoints = undefined;
      this._autoswitch = undefined;
      this._enabled = undefined;
      this._masqueEndpoints = undefined;
      this._wireguardEndpoints = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._allowManualOverride = value.allowManualOverride;
      this._apiEndpoints = value.apiEndpoints;
      this._autoswitch = value.autoswitch;
      this._enabled = value.enabled;
      this._masqueEndpoints = value.masqueEndpoints;
      this._wireguardEndpoints = value.wireguardEndpoints;
    }
  }

  // allow_manual_override - computed: true, optional: true, required: false
  private _allowManualOverride?: boolean | cdktf.IResolvable; 
  public get allowManualOverride() {
    return this.getBooleanAttribute('allow_manual_override');
  }
  public set allowManualOverride(value: boolean | cdktf.IResolvable) {
    this._allowManualOverride = value;
  }
  public resetAllowManualOverride() {
    this._allowManualOverride = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get allowManualOverrideInput() {
    return this._allowManualOverride;
  }

  // api_endpoints - computed: false, optional: false, required: true
  private _apiEndpoints?: string[]; 
  public get apiEndpoints() {
    return this.getListAttribute('api_endpoints');
  }
  public set apiEndpoints(value: string[]) {
    this._apiEndpoints = value;
  }
  // Temporarily expose input value. Use with caution.
  public get apiEndpointsInput() {
    return this._apiEndpoints;
  }

  // autoswitch - computed: true, optional: true, required: false
  private _autoswitch?: boolean | cdktf.IResolvable; 
  public get autoswitch() {
    return this.getBooleanAttribute('autoswitch');
  }
  public set autoswitch(value: boolean | cdktf.IResolvable) {
    this._autoswitch = value;
  }
  public resetAutoswitch() {
    this._autoswitch = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get autoswitchInput() {
    return this._autoswitch;
  }

  // enabled - computed: false, optional: false, required: true
  private _enabled?: boolean | cdktf.IResolvable; 
  public get enabled() {
    return this.getBooleanAttribute('enabled');
  }
  public set enabled(value: boolean | cdktf.IResolvable) {
    this._enabled = value;
  }
  // Temporarily expose input value. Use with caution.
  public get enabledInput() {
    return this._enabled;
  }

  // masque_endpoints - computed: false, optional: false, required: true
  private _masqueEndpoints?: string[]; 
  public get masqueEndpoints() {
    return this.getListAttribute('masque_endpoints');
  }
  public set masqueEndpoints(value: string[]) {
    this._masqueEndpoints = value;
  }
  // Temporarily expose input value. Use with caution.
  public get masqueEndpointsInput() {
    return this._masqueEndpoints;
  }

  // wireguard_endpoints - computed: false, optional: false, required: true
  private _wireguardEndpoints?: string[]; 
  public get wireguardEndpoints() {
    return this.getListAttribute('wireguard_endpoints');
  }
  public set wireguardEndpoints(value: string[]) {
    this._wireguardEndpoints = value;
  }
  // Temporarily expose input value. Use with caution.
  public get wireguardEndpointsInput() {
    return this._wireguardEndpoints;
  }
}
export interface ZeroTrustDeviceCustomProfileInclude {
  /**
  * The address in CIDR format to include in the tunnel. If `address` is present, `host` must not be present.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#address ZeroTrustDeviceCustomProfile#address}
  */
  readonly address?: string;
  /**
  * A description of the Split Tunnel item, displayed in the client UI.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#description ZeroTrustDeviceCustomProfile#description}
  */
  readonly description?: string;
  /**
  * The domain name to include in the tunnel. If `host` is present, `address` must not be present.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#host ZeroTrustDeviceCustomProfile#host}
  */
  readonly host?: string;
}

export function zeroTrustDeviceCustomProfileIncludeToTerraform(struct?: ZeroTrustDeviceCustomProfileInclude | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    address: cdktf.stringToTerraform(struct!.address),
    description: cdktf.stringToTerraform(struct!.description),
    host: cdktf.stringToTerraform(struct!.host),
  }
}


export function zeroTrustDeviceCustomProfileIncludeToHclTerraform(struct?: ZeroTrustDeviceCustomProfileInclude | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    address: {
      value: cdktf.stringToHclTerraform(struct!.address),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    description: {
      value: cdktf.stringToHclTerraform(struct!.description),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    host: {
      value: cdktf.stringToHclTerraform(struct!.host),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class ZeroTrustDeviceCustomProfileIncludeOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): ZeroTrustDeviceCustomProfileInclude | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._address !== undefined) {
      hasAnyValues = true;
      internalValueResult.address = this._address;
    }
    if (this._description !== undefined) {
      hasAnyValues = true;
      internalValueResult.description = this._description;
    }
    if (this._host !== undefined) {
      hasAnyValues = true;
      internalValueResult.host = this._host;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: ZeroTrustDeviceCustomProfileInclude | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._address = undefined;
      this._description = undefined;
      this._host = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._address = value.address;
      this._description = value.description;
      this._host = value.host;
    }
  }

  // address - computed: true, optional: true, required: false
  private _address?: string; 
  public get address() {
    return this.getStringAttribute('address');
  }
  public set address(value: string) {
    this._address = value;
  }
  public resetAddress() {
    this._address = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get addressInput() {
    return this._address;
  }

  // description - computed: true, optional: true, required: false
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

  // host - computed: true, optional: true, required: false
  private _host?: string; 
  public get host() {
    return this.getStringAttribute('host');
  }
  public set host(value: string) {
    this._host = value;
  }
  public resetHost() {
    this._host = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get hostInput() {
    return this._host;
  }
}

export class ZeroTrustDeviceCustomProfileIncludeList extends cdktf.ComplexList {
  public internalValue? : ZeroTrustDeviceCustomProfileInclude[] | cdktf.IResolvable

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
  public get(index: number): ZeroTrustDeviceCustomProfileIncludeOutputReference {
    return new ZeroTrustDeviceCustomProfileIncludeOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface ZeroTrustDeviceCustomProfileServiceModeV2 {
  /**
  * The mode to run the WARP client under.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#mode ZeroTrustDeviceCustomProfile#mode}
  */
  readonly mode?: string;
  /**
  * The port number when used with proxy mode.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#port ZeroTrustDeviceCustomProfile#port}
  */
  readonly port?: number;
}

export function zeroTrustDeviceCustomProfileServiceModeV2ToTerraform(struct?: ZeroTrustDeviceCustomProfileServiceModeV2 | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    mode: cdktf.stringToTerraform(struct!.mode),
    port: cdktf.numberToTerraform(struct!.port),
  }
}


export function zeroTrustDeviceCustomProfileServiceModeV2ToHclTerraform(struct?: ZeroTrustDeviceCustomProfileServiceModeV2 | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    mode: {
      value: cdktf.stringToHclTerraform(struct!.mode),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    port: {
      value: cdktf.numberToHclTerraform(struct!.port),
      isBlock: false,
      type: "simple",
      storageClassType: "number",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class ZeroTrustDeviceCustomProfileServiceModeV2OutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): ZeroTrustDeviceCustomProfileServiceModeV2 | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._mode !== undefined) {
      hasAnyValues = true;
      internalValueResult.mode = this._mode;
    }
    if (this._port !== undefined) {
      hasAnyValues = true;
      internalValueResult.port = this._port;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: ZeroTrustDeviceCustomProfileServiceModeV2 | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._mode = undefined;
      this._port = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._mode = value.mode;
      this._port = value.port;
    }
  }

  // mode - computed: true, optional: true, required: false
  private _mode?: string; 
  public get mode() {
    return this.getStringAttribute('mode');
  }
  public set mode(value: string) {
    this._mode = value;
  }
  public resetMode() {
    this._mode = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get modeInput() {
    return this._mode;
  }

  // port - computed: true, optional: true, required: false
  private _port?: number; 
  public get port() {
    return this.getNumberAttribute('port');
  }
  public set port(value: number) {
    this._port = value;
  }
  public resetPort() {
    this._port = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get portInput() {
    return this._port;
  }
}
export interface ZeroTrustDeviceCustomProfileTargetTests {
}

export function zeroTrustDeviceCustomProfileTargetTestsToTerraform(struct?: ZeroTrustDeviceCustomProfileTargetTests): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
  }
}


export function zeroTrustDeviceCustomProfileTargetTestsToHclTerraform(struct?: ZeroTrustDeviceCustomProfileTargetTests): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
  };
  return attrs;
}

export class ZeroTrustDeviceCustomProfileTargetTestsOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): ZeroTrustDeviceCustomProfileTargetTests | undefined {
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: ZeroTrustDeviceCustomProfileTargetTests | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
    }
  }

  // id - computed: true, optional: false, required: false
  public get id() {
    return this.getStringAttribute('id');
  }

  // name - computed: true, optional: false, required: false
  public get name() {
    return this.getStringAttribute('name');
  }
}

export class ZeroTrustDeviceCustomProfileTargetTestsList extends cdktf.ComplexList {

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
  public get(index: number): ZeroTrustDeviceCustomProfileTargetTestsOutputReference {
    return new ZeroTrustDeviceCustomProfileTargetTestsOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface ZeroTrustDeviceCustomProfileVirtualNetworks {
  /**
  * List of virtual network IDs the device is allowed to access. When virtual_networks is set, at least one entry is required.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#allowed ZeroTrustDeviceCustomProfile#allowed}
  */
  readonly allowed: string[];
  /**
  * The default virtual network ID. Must be included in the `allowed` list.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#default ZeroTrustDeviceCustomProfile#default}
  */
  readonly default: string;
}

export function zeroTrustDeviceCustomProfileVirtualNetworksToTerraform(struct?: ZeroTrustDeviceCustomProfileVirtualNetworks | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    allowed: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.allowed),
    default: cdktf.stringToTerraform(struct!.default),
  }
}


export function zeroTrustDeviceCustomProfileVirtualNetworksToHclTerraform(struct?: ZeroTrustDeviceCustomProfileVirtualNetworks | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    allowed: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.allowed),
      isBlock: false,
      type: "list",
      storageClassType: "stringList",
    },
    default: {
      value: cdktf.stringToHclTerraform(struct!.default),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class ZeroTrustDeviceCustomProfileVirtualNetworksOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): ZeroTrustDeviceCustomProfileVirtualNetworks | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._allowed !== undefined) {
      hasAnyValues = true;
      internalValueResult.allowed = this._allowed;
    }
    if (this._default !== undefined) {
      hasAnyValues = true;
      internalValueResult.default = this._default;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: ZeroTrustDeviceCustomProfileVirtualNetworks | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._allowed = undefined;
      this._default = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._allowed = value.allowed;
      this._default = value.default;
    }
  }

  // allowed - computed: false, optional: false, required: true
  private _allowed?: string[]; 
  public get allowed() {
    return this.getListAttribute('allowed');
  }
  public set allowed(value: string[]) {
    this._allowed = value;
  }
  // Temporarily expose input value. Use with caution.
  public get allowedInput() {
    return this._allowed;
  }

  // default - computed: false, optional: false, required: true
  private _default?: string; 
  public get default() {
    return this.getStringAttribute('default');
  }
  public set default(value: string) {
    this._default = value;
  }
  // Temporarily expose input value. Use with caution.
  public get defaultInput() {
    return this._default;
  }
}

/**
* Represents a {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile cloudflare_zero_trust_device_custom_profile}
*/
export class ZeroTrustDeviceCustomProfile extends cdktf.TerraformResource {

  // =================
  // STATIC PROPERTIES
  // =================
  public static readonly tfResourceType = "cloudflare_zero_trust_device_custom_profile";

  // ==============
  // STATIC Methods
  // ==============
  /**
  * Generates CDKTF code for importing a ZeroTrustDeviceCustomProfile resource upon running "cdktf plan <stack-name>"
  * @param scope The scope in which to define this construct
  * @param importToId The construct id used in the generated config for the ZeroTrustDeviceCustomProfile to import
  * @param importFromId The id of the existing ZeroTrustDeviceCustomProfile that should be imported. Refer to the {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile#import import section} in the documentation of this resource for the id to use
  * @param provider? Optional instance of the provider where the ZeroTrustDeviceCustomProfile to import is found
  */
  public static generateConfigForImport(scope: Construct, importToId: string, importFromId: string, provider?: cdktf.TerraformProvider) {
        return new cdktf.ImportableResource(scope, importToId, { terraformResourceType: "cloudflare_zero_trust_device_custom_profile", importId: importFromId, provider });
      }

  // ===========
  // INITIALIZER
  // ===========

  /**
  * Create a new {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/zero_trust_device_custom_profile cloudflare_zero_trust_device_custom_profile} Resource
  *
  * @param scope The scope in which to define this construct
  * @param id The scoped construct ID. Must be unique amongst siblings in the same scope
  * @param options ZeroTrustDeviceCustomProfileConfig
  */
  public constructor(scope: Construct, id: string, config: ZeroTrustDeviceCustomProfileConfig) {
    super(scope, id, {
      terraformResourceType: 'cloudflare_zero_trust_device_custom_profile',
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
    this._allowModeSwitch = config.allowModeSwitch;
    this._allowUpdates = config.allowUpdates;
    this._allowedToLeave = config.allowedToLeave;
    this._alwaysExclude = config.alwaysExclude;
    this._alwaysInclude = config.alwaysInclude;
    this._autoConnect = config.autoConnect;
    this._browserExtensionConfig.internalValue = config.browserExtensionConfig;
    this._captivePortal = config.captivePortal;
    this._description = config.description;
    this._disableAutoFallback = config.disableAutoFallback;
    this._dnsSearchSuffixes.internalValue = config.dnsSearchSuffixes;
    this._enableDeviceCredentialAuthentication = config.enableDeviceCredentialAuthentication;
    this._enableNetbt = config.enableNetbt;
    this._enabled = config.enabled;
    this._exclude.internalValue = config.exclude;
    this._excludeOfficeIps = config.excludeOfficeIps;
    this._globalAcceleration.internalValue = config.globalAcceleration;
    this._include.internalValue = config.include;
    this._lanAllowMinutes = config.lanAllowMinutes;
    this._lanAllowSubnetSize = config.lanAllowSubnetSize;
    this._match = config.match;
    this._name = config.name;
    this._precedence = config.precedence;
    this._profileType = config.profileType;
    this._registerInterfaceIpWithDns = config.registerInterfaceIpWithDns;
    this._sccmVpnBoundarySupport = config.sccmVpnBoundarySupport;
    this._serviceModeV2.internalValue = config.serviceModeV2;
    this._speedTestSettings = config.speedTestSettings;
    this._supportUrl = config.supportUrl;
    this._switchLocked = config.switchLocked;
    this._tunnelProtocol = config.tunnelProtocol;
    this._uninstallProtection = config.uninstallProtection;
    this._virtualNetworks.internalValue = config.virtualNetworks;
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

  // allow_mode_switch - computed: true, optional: true, required: false
  private _allowModeSwitch?: boolean | cdktf.IResolvable; 
  public get allowModeSwitch() {
    return this.getBooleanAttribute('allow_mode_switch');
  }
  public set allowModeSwitch(value: boolean | cdktf.IResolvable) {
    this._allowModeSwitch = value;
  }
  public resetAllowModeSwitch() {
    this._allowModeSwitch = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get allowModeSwitchInput() {
    return this._allowModeSwitch;
  }

  // allow_updates - computed: true, optional: true, required: false
  private _allowUpdates?: boolean | cdktf.IResolvable; 
  public get allowUpdates() {
    return this.getBooleanAttribute('allow_updates');
  }
  public set allowUpdates(value: boolean | cdktf.IResolvable) {
    this._allowUpdates = value;
  }
  public resetAllowUpdates() {
    this._allowUpdates = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get allowUpdatesInput() {
    return this._allowUpdates;
  }

  // allowed_to_leave - computed: true, optional: true, required: false
  private _allowedToLeave?: boolean | cdktf.IResolvable; 
  public get allowedToLeave() {
    return this.getBooleanAttribute('allowed_to_leave');
  }
  public set allowedToLeave(value: boolean | cdktf.IResolvable) {
    this._allowedToLeave = value;
  }
  public resetAllowedToLeave() {
    this._allowedToLeave = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get allowedToLeaveInput() {
    return this._allowedToLeave;
  }

  // always_exclude - computed: false, optional: true, required: false
  private _alwaysExclude?: { [key: string]: string }[] | cdktf.IResolvable; 
  public get alwaysExclude() {
    return this.interpolationForAttribute('always_exclude');
  }
  public set alwaysExclude(value: { [key: string]: string }[] | cdktf.IResolvable) {
    this._alwaysExclude = value;
  }
  public resetAlwaysExclude() {
    this._alwaysExclude = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get alwaysExcludeInput() {
    return this._alwaysExclude;
  }

  // always_include - computed: false, optional: true, required: false
  private _alwaysInclude?: { [key: string]: string }[] | cdktf.IResolvable; 
  public get alwaysInclude() {
    return this.interpolationForAttribute('always_include');
  }
  public set alwaysInclude(value: { [key: string]: string }[] | cdktf.IResolvable) {
    this._alwaysInclude = value;
  }
  public resetAlwaysInclude() {
    this._alwaysInclude = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get alwaysIncludeInput() {
    return this._alwaysInclude;
  }

  // auto_connect - computed: true, optional: true, required: false
  private _autoConnect?: number; 
  public get autoConnect() {
    return this.getNumberAttribute('auto_connect');
  }
  public set autoConnect(value: number) {
    this._autoConnect = value;
  }
  public resetAutoConnect() {
    this._autoConnect = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get autoConnectInput() {
    return this._autoConnect;
  }

  // browser_extension_config - computed: false, optional: true, required: false
  private _browserExtensionConfig = new ZeroTrustDeviceCustomProfileBrowserExtensionConfigOutputReference(this, "browser_extension_config");
  public get browserExtensionConfig() {
    return this._browserExtensionConfig;
  }
  public putBrowserExtensionConfig(value: ZeroTrustDeviceCustomProfileBrowserExtensionConfig) {
    this._browserExtensionConfig.internalValue = value;
  }
  public resetBrowserExtensionConfig() {
    this._browserExtensionConfig.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get browserExtensionConfigInput() {
    return this._browserExtensionConfig.internalValue;
  }

  // captive_portal - computed: true, optional: true, required: false
  private _captivePortal?: number; 
  public get captivePortal() {
    return this.getNumberAttribute('captive_portal');
  }
  public set captivePortal(value: number) {
    this._captivePortal = value;
  }
  public resetCaptivePortal() {
    this._captivePortal = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get captivePortalInput() {
    return this._captivePortal;
  }

  // default - computed: true, optional: false, required: false
  public get default() {
    return this.getBooleanAttribute('default');
  }

  // description - computed: true, optional: true, required: false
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

  // disable_auto_fallback - computed: true, optional: true, required: false
  private _disableAutoFallback?: boolean | cdktf.IResolvable; 
  public get disableAutoFallback() {
    return this.getBooleanAttribute('disable_auto_fallback');
  }
  public set disableAutoFallback(value: boolean | cdktf.IResolvable) {
    this._disableAutoFallback = value;
  }
  public resetDisableAutoFallback() {
    this._disableAutoFallback = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get disableAutoFallbackInput() {
    return this._disableAutoFallback;
  }

  // dns_search_suffixes - computed: true, optional: true, required: false
  private _dnsSearchSuffixes = new ZeroTrustDeviceCustomProfileDnsSearchSuffixesList(this, "dns_search_suffixes", false);
  public get dnsSearchSuffixes() {
    return this._dnsSearchSuffixes;
  }
  public putDnsSearchSuffixes(value: ZeroTrustDeviceCustomProfileDnsSearchSuffixes[] | cdktf.IResolvable) {
    this._dnsSearchSuffixes.internalValue = value;
  }
  public resetDnsSearchSuffixes() {
    this._dnsSearchSuffixes.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get dnsSearchSuffixesInput() {
    return this._dnsSearchSuffixes.internalValue;
  }

  // enable_device_credential_authentication - computed: true, optional: true, required: false
  private _enableDeviceCredentialAuthentication?: boolean | cdktf.IResolvable; 
  public get enableDeviceCredentialAuthentication() {
    return this.getBooleanAttribute('enable_device_credential_authentication');
  }
  public set enableDeviceCredentialAuthentication(value: boolean | cdktf.IResolvable) {
    this._enableDeviceCredentialAuthentication = value;
  }
  public resetEnableDeviceCredentialAuthentication() {
    this._enableDeviceCredentialAuthentication = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get enableDeviceCredentialAuthenticationInput() {
    return this._enableDeviceCredentialAuthentication;
  }

  // enable_netbt - computed: true, optional: true, required: false
  private _enableNetbt?: boolean | cdktf.IResolvable; 
  public get enableNetbt() {
    return this.getBooleanAttribute('enable_netbt');
  }
  public set enableNetbt(value: boolean | cdktf.IResolvable) {
    this._enableNetbt = value;
  }
  public resetEnableNetbt() {
    this._enableNetbt = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get enableNetbtInput() {
    return this._enableNetbt;
  }

  // enabled - computed: true, optional: true, required: false
  private _enabled?: boolean | cdktf.IResolvable; 
  public get enabled() {
    return this.getBooleanAttribute('enabled');
  }
  public set enabled(value: boolean | cdktf.IResolvable) {
    this._enabled = value;
  }
  public resetEnabled() {
    this._enabled = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get enabledInput() {
    return this._enabled;
  }

  // exclude - computed: true, optional: true, required: false
  private _exclude = new ZeroTrustDeviceCustomProfileExcludeList(this, "exclude", false);
  public get exclude() {
    return this._exclude;
  }
  public putExclude(value: ZeroTrustDeviceCustomProfileExclude[] | cdktf.IResolvable) {
    this._exclude.internalValue = value;
  }
  public resetExclude() {
    this._exclude.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get excludeInput() {
    return this._exclude.internalValue;
  }

  // exclude_office_ips - computed: true, optional: true, required: false
  private _excludeOfficeIps?: boolean | cdktf.IResolvable; 
  public get excludeOfficeIps() {
    return this.getBooleanAttribute('exclude_office_ips');
  }
  public set excludeOfficeIps(value: boolean | cdktf.IResolvable) {
    this._excludeOfficeIps = value;
  }
  public resetExcludeOfficeIps() {
    this._excludeOfficeIps = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get excludeOfficeIpsInput() {
    return this._excludeOfficeIps;
  }

  // fallback_domains - computed: true, optional: false, required: false
  private _fallbackDomains = new ZeroTrustDeviceCustomProfileFallbackDomainsList(this, "fallback_domains", false);
  public get fallbackDomains() {
    return this._fallbackDomains;
  }

  // gateway_unique_id - computed: true, optional: false, required: false
  public get gatewayUniqueId() {
    return this.getStringAttribute('gateway_unique_id');
  }

  // global_acceleration - computed: false, optional: true, required: false
  private _globalAcceleration = new ZeroTrustDeviceCustomProfileGlobalAccelerationOutputReference(this, "global_acceleration");
  public get globalAcceleration() {
    return this._globalAcceleration;
  }
  public putGlobalAcceleration(value: ZeroTrustDeviceCustomProfileGlobalAcceleration) {
    this._globalAcceleration.internalValue = value;
  }
  public resetGlobalAcceleration() {
    this._globalAcceleration.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get globalAccelerationInput() {
    return this._globalAcceleration.internalValue;
  }

  // id - computed: true, optional: false, required: false
  public get id() {
    return this.getStringAttribute('id');
  }

  // include - computed: true, optional: true, required: false
  private _include = new ZeroTrustDeviceCustomProfileIncludeList(this, "include", false);
  public get include() {
    return this._include;
  }
  public putInclude(value: ZeroTrustDeviceCustomProfileInclude[] | cdktf.IResolvable) {
    this._include.internalValue = value;
  }
  public resetInclude() {
    this._include.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get includeInput() {
    return this._include.internalValue;
  }

  // lan_allow_minutes - computed: false, optional: true, required: false
  private _lanAllowMinutes?: number; 
  public get lanAllowMinutes() {
    return this.getNumberAttribute('lan_allow_minutes');
  }
  public set lanAllowMinutes(value: number) {
    this._lanAllowMinutes = value;
  }
  public resetLanAllowMinutes() {
    this._lanAllowMinutes = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get lanAllowMinutesInput() {
    return this._lanAllowMinutes;
  }

  // lan_allow_subnet_size - computed: false, optional: true, required: false
  private _lanAllowSubnetSize?: number; 
  public get lanAllowSubnetSize() {
    return this.getNumberAttribute('lan_allow_subnet_size');
  }
  public set lanAllowSubnetSize(value: number) {
    this._lanAllowSubnetSize = value;
  }
  public resetLanAllowSubnetSize() {
    this._lanAllowSubnetSize = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get lanAllowSubnetSizeInput() {
    return this._lanAllowSubnetSize;
  }

  // match - computed: false, optional: true, required: false
  private _match?: string; 
  public get match() {
    return this.getStringAttribute('match');
  }
  public set match(value: string) {
    this._match = value;
  }
  public resetMatch() {
    this._match = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get matchInput() {
    return this._match;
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

  // policy_id - computed: true, optional: false, required: false
  public get policyId() {
    return this.getStringAttribute('policy_id');
  }

  // precedence - computed: true, optional: true, required: false
  private _precedence?: number; 
  public get precedence() {
    return this.getNumberAttribute('precedence');
  }
  public set precedence(value: number) {
    this._precedence = value;
  }
  public resetPrecedence() {
    this._precedence = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get precedenceInput() {
    return this._precedence;
  }

  // profile_type - computed: true, optional: true, required: false
  private _profileType?: string; 
  public get profileType() {
    return this.getStringAttribute('profile_type');
  }
  public set profileType(value: string) {
    this._profileType = value;
  }
  public resetProfileType() {
    this._profileType = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get profileTypeInput() {
    return this._profileType;
  }

  // register_interface_ip_with_dns - computed: true, optional: true, required: false
  private _registerInterfaceIpWithDns?: boolean | cdktf.IResolvable; 
  public get registerInterfaceIpWithDns() {
    return this.getBooleanAttribute('register_interface_ip_with_dns');
  }
  public set registerInterfaceIpWithDns(value: boolean | cdktf.IResolvable) {
    this._registerInterfaceIpWithDns = value;
  }
  public resetRegisterInterfaceIpWithDns() {
    this._registerInterfaceIpWithDns = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get registerInterfaceIpWithDnsInput() {
    return this._registerInterfaceIpWithDns;
  }

  // sccm_vpn_boundary_support - computed: true, optional: true, required: false
  private _sccmVpnBoundarySupport?: boolean | cdktf.IResolvable; 
  public get sccmVpnBoundarySupport() {
    return this.getBooleanAttribute('sccm_vpn_boundary_support');
  }
  public set sccmVpnBoundarySupport(value: boolean | cdktf.IResolvable) {
    this._sccmVpnBoundarySupport = value;
  }
  public resetSccmVpnBoundarySupport() {
    this._sccmVpnBoundarySupport = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get sccmVpnBoundarySupportInput() {
    return this._sccmVpnBoundarySupport;
  }

  // service_mode_v2 - computed: true, optional: true, required: false
  private _serviceModeV2 = new ZeroTrustDeviceCustomProfileServiceModeV2OutputReference(this, "service_mode_v2");
  public get serviceModeV2() {
    return this._serviceModeV2;
  }
  public putServiceModeV2(value: ZeroTrustDeviceCustomProfileServiceModeV2) {
    this._serviceModeV2.internalValue = value;
  }
  public resetServiceModeV2() {
    this._serviceModeV2.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get serviceModeV2Input() {
    return this._serviceModeV2.internalValue;
  }

  // speed_test_settings - computed: false, optional: true, required: false
  private _speedTestSettings?: { [key: string]: string }; 
  public get speedTestSettings() {
    return this.getStringMapAttribute('speed_test_settings');
  }
  public set speedTestSettings(value: { [key: string]: string }) {
    this._speedTestSettings = value;
  }
  public resetSpeedTestSettings() {
    this._speedTestSettings = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get speedTestSettingsInput() {
    return this._speedTestSettings;
  }

  // support_url - computed: true, optional: true, required: false
  private _supportUrl?: string; 
  public get supportUrl() {
    return this.getStringAttribute('support_url');
  }
  public set supportUrl(value: string) {
    this._supportUrl = value;
  }
  public resetSupportUrl() {
    this._supportUrl = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get supportUrlInput() {
    return this._supportUrl;
  }

  // switch_locked - computed: true, optional: true, required: false
  private _switchLocked?: boolean | cdktf.IResolvable; 
  public get switchLocked() {
    return this.getBooleanAttribute('switch_locked');
  }
  public set switchLocked(value: boolean | cdktf.IResolvable) {
    this._switchLocked = value;
  }
  public resetSwitchLocked() {
    this._switchLocked = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get switchLockedInput() {
    return this._switchLocked;
  }

  // target_tests - computed: true, optional: false, required: false
  private _targetTests = new ZeroTrustDeviceCustomProfileTargetTestsList(this, "target_tests", false);
  public get targetTests() {
    return this._targetTests;
  }

  // tunnel_protocol - computed: true, optional: true, required: false
  private _tunnelProtocol?: string; 
  public get tunnelProtocol() {
    return this.getStringAttribute('tunnel_protocol');
  }
  public set tunnelProtocol(value: string) {
    this._tunnelProtocol = value;
  }
  public resetTunnelProtocol() {
    this._tunnelProtocol = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get tunnelProtocolInput() {
    return this._tunnelProtocol;
  }

  // uninstall_protection - computed: true, optional: true, required: false
  private _uninstallProtection?: boolean | cdktf.IResolvable; 
  public get uninstallProtection() {
    return this.getBooleanAttribute('uninstall_protection');
  }
  public set uninstallProtection(value: boolean | cdktf.IResolvable) {
    this._uninstallProtection = value;
  }
  public resetUninstallProtection() {
    this._uninstallProtection = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get uninstallProtectionInput() {
    return this._uninstallProtection;
  }

  // virtual_networks - computed: false, optional: true, required: false
  private _virtualNetworks = new ZeroTrustDeviceCustomProfileVirtualNetworksOutputReference(this, "virtual_networks");
  public get virtualNetworks() {
    return this._virtualNetworks;
  }
  public putVirtualNetworks(value: ZeroTrustDeviceCustomProfileVirtualNetworks) {
    this._virtualNetworks.internalValue = value;
  }
  public resetVirtualNetworks() {
    this._virtualNetworks.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get virtualNetworksInput() {
    return this._virtualNetworks.internalValue;
  }

  // =========
  // SYNTHESIS
  // =========

  protected synthesizeAttributes(): { [name: string]: any } {
    return {
      account_id: cdktf.stringToTerraform(this._accountId),
      allow_mode_switch: cdktf.booleanToTerraform(this._allowModeSwitch),
      allow_updates: cdktf.booleanToTerraform(this._allowUpdates),
      allowed_to_leave: cdktf.booleanToTerraform(this._allowedToLeave),
      always_exclude: cdktf.listMapper(cdktf.hashMapper(cdktf.stringToTerraform), false)(this._alwaysExclude),
      always_include: cdktf.listMapper(cdktf.hashMapper(cdktf.stringToTerraform), false)(this._alwaysInclude),
      auto_connect: cdktf.numberToTerraform(this._autoConnect),
      browser_extension_config: zeroTrustDeviceCustomProfileBrowserExtensionConfigToTerraform(this._browserExtensionConfig.internalValue),
      captive_portal: cdktf.numberToTerraform(this._captivePortal),
      description: cdktf.stringToTerraform(this._description),
      disable_auto_fallback: cdktf.booleanToTerraform(this._disableAutoFallback),
      dns_search_suffixes: cdktf.listMapper(zeroTrustDeviceCustomProfileDnsSearchSuffixesToTerraform, false)(this._dnsSearchSuffixes.internalValue),
      enable_device_credential_authentication: cdktf.booleanToTerraform(this._enableDeviceCredentialAuthentication),
      enable_netbt: cdktf.booleanToTerraform(this._enableNetbt),
      enabled: cdktf.booleanToTerraform(this._enabled),
      exclude: cdktf.listMapper(zeroTrustDeviceCustomProfileExcludeToTerraform, false)(this._exclude.internalValue),
      exclude_office_ips: cdktf.booleanToTerraform(this._excludeOfficeIps),
      global_acceleration: zeroTrustDeviceCustomProfileGlobalAccelerationToTerraform(this._globalAcceleration.internalValue),
      include: cdktf.listMapper(zeroTrustDeviceCustomProfileIncludeToTerraform, false)(this._include.internalValue),
      lan_allow_minutes: cdktf.numberToTerraform(this._lanAllowMinutes),
      lan_allow_subnet_size: cdktf.numberToTerraform(this._lanAllowSubnetSize),
      match: cdktf.stringToTerraform(this._match),
      name: cdktf.stringToTerraform(this._name),
      precedence: cdktf.numberToTerraform(this._precedence),
      profile_type: cdktf.stringToTerraform(this._profileType),
      register_interface_ip_with_dns: cdktf.booleanToTerraform(this._registerInterfaceIpWithDns),
      sccm_vpn_boundary_support: cdktf.booleanToTerraform(this._sccmVpnBoundarySupport),
      service_mode_v2: zeroTrustDeviceCustomProfileServiceModeV2ToTerraform(this._serviceModeV2.internalValue),
      speed_test_settings: cdktf.hashMapper(cdktf.stringToTerraform)(this._speedTestSettings),
      support_url: cdktf.stringToTerraform(this._supportUrl),
      switch_locked: cdktf.booleanToTerraform(this._switchLocked),
      tunnel_protocol: cdktf.stringToTerraform(this._tunnelProtocol),
      uninstall_protection: cdktf.booleanToTerraform(this._uninstallProtection),
      virtual_networks: zeroTrustDeviceCustomProfileVirtualNetworksToTerraform(this._virtualNetworks.internalValue),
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
      allow_mode_switch: {
        value: cdktf.booleanToHclTerraform(this._allowModeSwitch),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      allow_updates: {
        value: cdktf.booleanToHclTerraform(this._allowUpdates),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      allowed_to_leave: {
        value: cdktf.booleanToHclTerraform(this._allowedToLeave),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      always_exclude: {
        value: cdktf.listMapperHcl(cdktf.hashMapperHcl(cdktf.stringToHclTerraform), false)(this._alwaysExclude),
        isBlock: false,
        type: "list",
        storageClassType: "stringMapList",
      },
      always_include: {
        value: cdktf.listMapperHcl(cdktf.hashMapperHcl(cdktf.stringToHclTerraform), false)(this._alwaysInclude),
        isBlock: false,
        type: "list",
        storageClassType: "stringMapList",
      },
      auto_connect: {
        value: cdktf.numberToHclTerraform(this._autoConnect),
        isBlock: false,
        type: "simple",
        storageClassType: "number",
      },
      browser_extension_config: {
        value: zeroTrustDeviceCustomProfileBrowserExtensionConfigToHclTerraform(this._browserExtensionConfig.internalValue),
        isBlock: true,
        type: "struct",
        storageClassType: "ZeroTrustDeviceCustomProfileBrowserExtensionConfig",
      },
      captive_portal: {
        value: cdktf.numberToHclTerraform(this._captivePortal),
        isBlock: false,
        type: "simple",
        storageClassType: "number",
      },
      description: {
        value: cdktf.stringToHclTerraform(this._description),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      disable_auto_fallback: {
        value: cdktf.booleanToHclTerraform(this._disableAutoFallback),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      dns_search_suffixes: {
        value: cdktf.listMapperHcl(zeroTrustDeviceCustomProfileDnsSearchSuffixesToHclTerraform, false)(this._dnsSearchSuffixes.internalValue),
        isBlock: true,
        type: "list",
        storageClassType: "ZeroTrustDeviceCustomProfileDnsSearchSuffixesList",
      },
      enable_device_credential_authentication: {
        value: cdktf.booleanToHclTerraform(this._enableDeviceCredentialAuthentication),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      enable_netbt: {
        value: cdktf.booleanToHclTerraform(this._enableNetbt),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      enabled: {
        value: cdktf.booleanToHclTerraform(this._enabled),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      exclude: {
        value: cdktf.listMapperHcl(zeroTrustDeviceCustomProfileExcludeToHclTerraform, false)(this._exclude.internalValue),
        isBlock: true,
        type: "list",
        storageClassType: "ZeroTrustDeviceCustomProfileExcludeList",
      },
      exclude_office_ips: {
        value: cdktf.booleanToHclTerraform(this._excludeOfficeIps),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      global_acceleration: {
        value: zeroTrustDeviceCustomProfileGlobalAccelerationToHclTerraform(this._globalAcceleration.internalValue),
        isBlock: true,
        type: "struct",
        storageClassType: "ZeroTrustDeviceCustomProfileGlobalAcceleration",
      },
      include: {
        value: cdktf.listMapperHcl(zeroTrustDeviceCustomProfileIncludeToHclTerraform, false)(this._include.internalValue),
        isBlock: true,
        type: "list",
        storageClassType: "ZeroTrustDeviceCustomProfileIncludeList",
      },
      lan_allow_minutes: {
        value: cdktf.numberToHclTerraform(this._lanAllowMinutes),
        isBlock: false,
        type: "simple",
        storageClassType: "number",
      },
      lan_allow_subnet_size: {
        value: cdktf.numberToHclTerraform(this._lanAllowSubnetSize),
        isBlock: false,
        type: "simple",
        storageClassType: "number",
      },
      match: {
        value: cdktf.stringToHclTerraform(this._match),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      name: {
        value: cdktf.stringToHclTerraform(this._name),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      precedence: {
        value: cdktf.numberToHclTerraform(this._precedence),
        isBlock: false,
        type: "simple",
        storageClassType: "number",
      },
      profile_type: {
        value: cdktf.stringToHclTerraform(this._profileType),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      register_interface_ip_with_dns: {
        value: cdktf.booleanToHclTerraform(this._registerInterfaceIpWithDns),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      sccm_vpn_boundary_support: {
        value: cdktf.booleanToHclTerraform(this._sccmVpnBoundarySupport),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      service_mode_v2: {
        value: zeroTrustDeviceCustomProfileServiceModeV2ToHclTerraform(this._serviceModeV2.internalValue),
        isBlock: true,
        type: "struct",
        storageClassType: "ZeroTrustDeviceCustomProfileServiceModeV2",
      },
      speed_test_settings: {
        value: cdktf.hashMapperHcl(cdktf.stringToHclTerraform)(this._speedTestSettings),
        isBlock: false,
        type: "map",
        storageClassType: "stringMap",
      },
      support_url: {
        value: cdktf.stringToHclTerraform(this._supportUrl),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      switch_locked: {
        value: cdktf.booleanToHclTerraform(this._switchLocked),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      tunnel_protocol: {
        value: cdktf.stringToHclTerraform(this._tunnelProtocol),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      uninstall_protection: {
        value: cdktf.booleanToHclTerraform(this._uninstallProtection),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      virtual_networks: {
        value: zeroTrustDeviceCustomProfileVirtualNetworksToHclTerraform(this._virtualNetworks.internalValue),
        isBlock: true,
        type: "struct",
        storageClassType: "ZeroTrustDeviceCustomProfileVirtualNetworks",
      },
    };

    // remove undefined attributes
    return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined ))
  }
}
