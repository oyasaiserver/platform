// https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version
// generated from terraform resource schema

import { Construct } from 'constructs';
import * as cdktf from 'cdktf';

// Configuration

export interface WorkerVersionConfig extends cdktf.TerraformMetaArguments {
  /**
  * Identifier.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#account_id WorkerVersion#account_id}
  */
  readonly accountId: string;
  /**
  * Metadata about the version.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#annotations WorkerVersion#annotations}
  */
  readonly annotations?: WorkerVersionAnnotations;
  /**
  * Configuration for assets within a Worker.
  * 
  * [`_headers`](https://developers.cloudflare.com/workers/static-assets/headers/#custom-headers) and
  * [`_redirects`](https://developers.cloudflare.com/workers/static-assets/redirects/) files should be
  * included as modules named `_headers` and `_redirects` with content type `text/plain`.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#assets WorkerVersion#assets}
  */
  readonly assets?: WorkerVersionAssets;
  /**
  * Bindings attached to the version, as an array of objects that
  * each name themselves. A create or patch request can send
  * `bindings` or `env`, and a read returns both. A request that
  * sends both fails with error 10021.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#bindings WorkerVersion#bindings}
  */
  readonly bindings?: WorkerVersionBindings[] | cdktf.IResolvable;
  /**
  * Global CacheW configuration for the Worker. When caching is on,
  * the platform provisions a `cloudflare.app` zone for the Worker.
  * A `type: worker` entry in the `exports` map can override this
  * value for a single entrypoint.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#cache_options WorkerVersion#cache_options}
  */
  readonly cacheOptions?: WorkerVersionCacheOptions;
  /**
  * Date indicating targeted support in the Workers runtime. Backwards incompatible fixes to the runtime following this date will not affect this Worker.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#compatibility_date WorkerVersion#compatibility_date}
  */
  readonly compatibilityDate?: string;
  /**
  * Enables or disables specific Workers runtime features, such as upcoming features or changes outside the `compatibility_date`.
  * 
  * Responses list only the flags this version sets explicitly and exclude behavior that `compatibility_date` enables. Responses omit the field when the list is empty, so a missing field means the version sets zero flags.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#compatibility_flags WorkerVersion#compatibility_flags}
  */
  readonly compatibilityFlags?: string[];
  /**
  * List of containers attached to a Worker. Containers can only be attached to Durable Object classes of this Worker script.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#containers WorkerVersion#containers}
  */
  readonly containers?: WorkerVersionContainers[] | cdktf.IResolvable;
  /**
  * If true, a deployment will be created that sends 100% of traffic to the new version.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#deploy WorkerVersion#deploy}
  */
  readonly deploy?: boolean | cdktf.IResolvable;
  /**
  * Declarative exports for the version, including Durable Object
  * classes (with their `storage` backend) and named Worker
  * entrypoints. On reads, tombstoned lifecycle entries are
  * omitted, so only live exports (`created` and
  * `expecting-transfer`) are returned. `exports` and `migrations`
  * are mutually exclusive on upload.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#exports WorkerVersion#exports}
  */
  readonly exports?: { [key: string]: WorkerVersionExports } | cdktf.IResolvable;
  /**
  * Optional properties to include in the response. `modules` includes the `modules` property, which contains code and may add several megabytes to the response size. `modules,sourcemaps` also includes the version's source maps in `modules`.
  * Available values: "modules", "modules,sourcemaps".
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#include WorkerVersion#include}
  */
  readonly include?: string;
  /**
  * Resource limits enforced at runtime.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#limits WorkerVersion#limits}
  */
  readonly limits?: WorkerVersionLimits;
  /**
  * The name of the main module in the `modules` array (e.g. the name of the module that exports a `fetch` handler).
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#main_module WorkerVersion#main_module}
  */
  readonly mainModule?: string;
  /**
  * Migrations for Durable Objects associated with the version. Migrations are applied when the version is deployed.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#migrations WorkerVersion#migrations}
  */
  readonly migrations?: WorkerVersionMigrations;
  /**
  * Code, sourcemaps, and other content used at runtime.
  * 
  * Source maps use content type `application/source-map`. Responses include them only when requested with
  * `include=modules,sourcemaps`. Workers stores the source map fields used to remap stack traces, so a returned
  * source map is equivalent to the uploaded file but not byte-identical.
  * 
  * This includes [`_headers`](https://developers.cloudflare.com/workers/static-assets/headers/#custom-headers) and
  * [`_redirects`](https://developers.cloudflare.com/workers/static-assets/redirects/) files used to configure
  * [Static Assets](https://developers.cloudflare.com/workers/static-assets/). `_headers` and `_redirects` files should be
  * included as modules named `_headers` and `_redirects` with content type `text/plain`.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#modules WorkerVersion#modules}
  */
  readonly modules?: WorkerVersionModules[] | cdktf.IResolvable;
  /**
  * The list of npm packages that were installed and used when this Worker
  * version was built.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#package_dependencies WorkerVersion#package_dependencies}
  */
  readonly packageDependencies?: WorkerVersionPackageDependencies[] | cdktf.IResolvable;
  /**
  * Configuration for [Smart Placement](https://developers.cloudflare.com/workers/configuration/smart-placement). Specify mode='smart' for Smart Placement, or one of region/hostname/host.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#placement WorkerVersion#placement}
  */
  readonly placement?: WorkerVersionPlacement;
  /**
  * Usage model for the version.
  * Available values: "standard", "bundled", "unbound".
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#usage_model WorkerVersion#usage_model}
  */
  readonly usageModel?: string;
  /**
  * Identifier for the Worker, which can be ID or name.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#worker_id WorkerVersion#worker_id}
  */
  readonly workerId: string;
}
export interface WorkerVersionAnnotations {
  /**
  * Human-readable message about the version. Truncated to 1000 bytes if longer.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#workers_message WorkerVersion#workers_message}
  */
  readonly workersMessage?: string;
  /**
  * User-provided identifier for the version. Maximum 100 bytes.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#workers_tag WorkerVersion#workers_tag}
  */
  readonly workersTag?: string;
}

export function workerVersionAnnotationsToTerraform(struct?: WorkerVersionAnnotations | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    workers_message: cdktf.stringToTerraform(struct!.workersMessage),
    workers_tag: cdktf.stringToTerraform(struct!.workersTag),
  }
}


export function workerVersionAnnotationsToHclTerraform(struct?: WorkerVersionAnnotations | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    workers_message: {
      value: cdktf.stringToHclTerraform(struct!.workersMessage),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    workers_tag: {
      value: cdktf.stringToHclTerraform(struct!.workersTag),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class WorkerVersionAnnotationsOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): WorkerVersionAnnotations | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._workersMessage !== undefined) {
      hasAnyValues = true;
      internalValueResult.workersMessage = this._workersMessage;
    }
    if (this._workersTag !== undefined) {
      hasAnyValues = true;
      internalValueResult.workersTag = this._workersTag;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionAnnotations | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._workersMessage = undefined;
      this._workersTag = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._workersMessage = value.workersMessage;
      this._workersTag = value.workersTag;
    }
  }

  // workers_message - computed: true, optional: true, required: false
  private _workersMessage?: string; 
  public get workersMessage() {
    return this.getStringAttribute('workers_message');
  }
  public set workersMessage(value: string) {
    this._workersMessage = value;
  }
  public resetWorkersMessage() {
    this._workersMessage = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get workersMessageInput() {
    return this._workersMessage;
  }

  // workers_tag - computed: true, optional: true, required: false
  private _workersTag?: string; 
  public get workersTag() {
    return this.getStringAttribute('workers_tag');
  }
  public set workersTag(value: string) {
    this._workersTag = value;
  }
  public resetWorkersTag() {
    this._workersTag = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get workersTagInput() {
    return this._workersTag;
  }

  // workers_triggered_by - computed: true, optional: false, required: false
  public get workersTriggeredBy() {
    return this.getStringAttribute('workers_triggered_by');
  }
}
export interface WorkerVersionAssetsConfig {
  /**
  * The public URL path prefix under which assets are served. A null request value resets it to `/`; responses represent the root as `/`. All versions in a gradual deployment must use the same canonical value. To change it, first deploy the version containing the change at 100%.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#base_path WorkerVersion#base_path}
  */
  readonly basePath?: string;
  /**
  * Determines the redirects and rewrites of requests for HTML content.
  * Available values: "auto-trailing-slash", "force-trailing-slash", "drop-trailing-slash", "none".
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#html_handling WorkerVersion#html_handling}
  */
  readonly htmlHandling?: string;
  /**
  * Determines the response when a request does not match a static asset, and there is no Worker script.
  * Available values: "none", "404-page", "single-page-application".
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#not_found_handling WorkerVersion#not_found_handling}
  */
  readonly notFoundHandling?: string;
  /**
  * When a boolean true, requests will always invoke the Worker script. Otherwise, attempt to serve an asset matching the request, falling back to the Worker script. When a list of strings, contains path rules to control routing to either the Worker or assets. Glob (*) and negative (!) rules are supported. Rules must start with either '/' or '!/'. At least one non-negative rule must be provided, and negative rules have higher precedence than non-negative rules.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#run_worker_first WorkerVersion#run_worker_first}
  */
  readonly runWorkerFirst?: { [key: string]: any };
}

export function workerVersionAssetsConfigToTerraform(struct?: WorkerVersionAssetsConfig | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    base_path: cdktf.stringToTerraform(struct!.basePath),
    html_handling: cdktf.stringToTerraform(struct!.htmlHandling),
    not_found_handling: cdktf.stringToTerraform(struct!.notFoundHandling),
    run_worker_first: cdktf.hashMapper(cdktf.anyToTerraform)(struct!.runWorkerFirst),
  }
}


export function workerVersionAssetsConfigToHclTerraform(struct?: WorkerVersionAssetsConfig | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    base_path: {
      value: cdktf.stringToHclTerraform(struct!.basePath),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    html_handling: {
      value: cdktf.stringToHclTerraform(struct!.htmlHandling),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    not_found_handling: {
      value: cdktf.stringToHclTerraform(struct!.notFoundHandling),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    run_worker_first: {
      value: cdktf.hashMapperHcl(cdktf.anyToHclTerraform)(struct!.runWorkerFirst),
      isBlock: false,
      type: "map",
      storageClassType: "anyMap",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class WorkerVersionAssetsConfigOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): WorkerVersionAssetsConfig | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._basePath !== undefined) {
      hasAnyValues = true;
      internalValueResult.basePath = this._basePath;
    }
    if (this._htmlHandling !== undefined) {
      hasAnyValues = true;
      internalValueResult.htmlHandling = this._htmlHandling;
    }
    if (this._notFoundHandling !== undefined) {
      hasAnyValues = true;
      internalValueResult.notFoundHandling = this._notFoundHandling;
    }
    if (this._runWorkerFirst !== undefined) {
      hasAnyValues = true;
      internalValueResult.runWorkerFirst = this._runWorkerFirst;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionAssetsConfig | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._basePath = undefined;
      this._htmlHandling = undefined;
      this._notFoundHandling = undefined;
      this._runWorkerFirst = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._basePath = value.basePath;
      this._htmlHandling = value.htmlHandling;
      this._notFoundHandling = value.notFoundHandling;
      this._runWorkerFirst = value.runWorkerFirst;
    }
  }

  // base_path - computed: true, optional: true, required: false
  private _basePath?: string; 
  public get basePath() {
    return this.getStringAttribute('base_path');
  }
  public set basePath(value: string) {
    this._basePath = value;
  }
  public resetBasePath() {
    this._basePath = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get basePathInput() {
    return this._basePath;
  }

  // html_handling - computed: false, optional: true, required: false
  private _htmlHandling?: string; 
  public get htmlHandling() {
    return this.getStringAttribute('html_handling');
  }
  public set htmlHandling(value: string) {
    this._htmlHandling = value;
  }
  public resetHtmlHandling() {
    this._htmlHandling = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get htmlHandlingInput() {
    return this._htmlHandling;
  }

  // not_found_handling - computed: false, optional: true, required: false
  private _notFoundHandling?: string; 
  public get notFoundHandling() {
    return this.getStringAttribute('not_found_handling');
  }
  public set notFoundHandling(value: string) {
    this._notFoundHandling = value;
  }
  public resetNotFoundHandling() {
    this._notFoundHandling = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get notFoundHandlingInput() {
    return this._notFoundHandling;
  }

  // run_worker_first - computed: false, optional: true, required: false
  private _runWorkerFirst?: { [key: string]: any }; 
  public get runWorkerFirst() {
    return this.getAnyMapAttribute('run_worker_first');
  }
  public set runWorkerFirst(value: { [key: string]: any }) {
    this._runWorkerFirst = value;
  }
  public resetRunWorkerFirst() {
    this._runWorkerFirst = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get runWorkerFirstInput() {
    return this._runWorkerFirst;
  }
}
export interface WorkerVersionAssets {
  /**
  * Configuration for assets within a Worker.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#config WorkerVersion#config}
  */
  readonly config?: WorkerVersionAssetsConfig;
  /**
  * Path to the directory containing asset files to upload.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#directory WorkerVersion#directory}
  */
  readonly directory?: string;
  /**
  * Token provided upon successful upload of all files from a registered manifest.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#jwt WorkerVersion#jwt}
  */
  readonly jwt?: string;
}

export function workerVersionAssetsToTerraform(struct?: WorkerVersionAssets | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    config: workerVersionAssetsConfigToTerraform(struct!.config),
    directory: cdktf.stringToTerraform(struct!.directory),
    jwt: cdktf.stringToTerraform(struct!.jwt),
  }
}


export function workerVersionAssetsToHclTerraform(struct?: WorkerVersionAssets | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    config: {
      value: workerVersionAssetsConfigToHclTerraform(struct!.config),
      isBlock: true,
      type: "struct",
      storageClassType: "WorkerVersionAssetsConfig",
    },
    directory: {
      value: cdktf.stringToHclTerraform(struct!.directory),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    jwt: {
      value: cdktf.stringToHclTerraform(struct!.jwt),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class WorkerVersionAssetsOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): WorkerVersionAssets | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._config?.internalValue !== undefined) {
      hasAnyValues = true;
      internalValueResult.config = this._config?.internalValue;
    }
    if (this._directory !== undefined) {
      hasAnyValues = true;
      internalValueResult.directory = this._directory;
    }
    if (this._jwt !== undefined) {
      hasAnyValues = true;
      internalValueResult.jwt = this._jwt;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionAssets | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._config.internalValue = undefined;
      this._directory = undefined;
      this._jwt = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._config.internalValue = value.config;
      this._directory = value.directory;
      this._jwt = value.jwt;
    }
  }

  // asset_manifest_sha256 - computed: true, optional: false, required: false
  public get assetManifestSha256() {
    return this.getStringAttribute('asset_manifest_sha256');
  }

  // config - computed: false, optional: true, required: false
  private _config = new WorkerVersionAssetsConfigOutputReference(this, "config");
  public get config() {
    return this._config;
  }
  public putConfig(value: WorkerVersionAssetsConfig) {
    this._config.internalValue = value;
  }
  public resetConfig() {
    this._config.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get configInput() {
    return this._config.internalValue;
  }

  // directory - computed: false, optional: true, required: false
  private _directory?: string; 
  public get directory() {
    return this.getStringAttribute('directory');
  }
  public set directory(value: string) {
    this._directory = value;
  }
  public resetDirectory() {
    this._directory = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get directoryInput() {
    return this._directory;
  }

  // jwt - computed: false, optional: true, required: false
  private _jwt?: string; 
  public get jwt() {
    return this.getStringAttribute('jwt');
  }
  public set jwt(value: string) {
    this._jwt = value;
  }
  public resetJwt() {
    this._jwt = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get jwtInput() {
    return this._jwt;
  }
}
export interface WorkerVersionBindingsOutboundParams {
  /**
  * Name of the parameter.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#name WorkerVersion#name}
  */
  readonly name: string;
}

export function workerVersionBindingsOutboundParamsToTerraform(struct?: WorkerVersionBindingsOutboundParams | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    name: cdktf.stringToTerraform(struct!.name),
  }
}


export function workerVersionBindingsOutboundParamsToHclTerraform(struct?: WorkerVersionBindingsOutboundParams | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    name: {
      value: cdktf.stringToHclTerraform(struct!.name),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class WorkerVersionBindingsOutboundParamsOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): WorkerVersionBindingsOutboundParams | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._name !== undefined) {
      hasAnyValues = true;
      internalValueResult.name = this._name;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionBindingsOutboundParams | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._name = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._name = value.name;
    }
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
}

export class WorkerVersionBindingsOutboundParamsList extends cdktf.ComplexList {
  public internalValue? : WorkerVersionBindingsOutboundParams[] | cdktf.IResolvable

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
  public get(index: number): WorkerVersionBindingsOutboundParamsOutputReference {
    return new WorkerVersionBindingsOutboundParamsOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface WorkerVersionBindingsOutboundWorker {
  /**
  * Entrypoint to invoke on the outbound worker.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#entrypoint WorkerVersion#entrypoint}
  */
  readonly entrypoint?: string;
  /**
  * Environment of the outbound worker.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#environment WorkerVersion#environment}
  */
  readonly environment?: string;
  /**
  * Name of the outbound worker.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#service WorkerVersion#service}
  */
  readonly service?: string;
}

export function workerVersionBindingsOutboundWorkerToTerraform(struct?: WorkerVersionBindingsOutboundWorker | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    entrypoint: cdktf.stringToTerraform(struct!.entrypoint),
    environment: cdktf.stringToTerraform(struct!.environment),
    service: cdktf.stringToTerraform(struct!.service),
  }
}


export function workerVersionBindingsOutboundWorkerToHclTerraform(struct?: WorkerVersionBindingsOutboundWorker | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    entrypoint: {
      value: cdktf.stringToHclTerraform(struct!.entrypoint),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    environment: {
      value: cdktf.stringToHclTerraform(struct!.environment),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    service: {
      value: cdktf.stringToHclTerraform(struct!.service),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class WorkerVersionBindingsOutboundWorkerOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): WorkerVersionBindingsOutboundWorker | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._entrypoint !== undefined) {
      hasAnyValues = true;
      internalValueResult.entrypoint = this._entrypoint;
    }
    if (this._environment !== undefined) {
      hasAnyValues = true;
      internalValueResult.environment = this._environment;
    }
    if (this._service !== undefined) {
      hasAnyValues = true;
      internalValueResult.service = this._service;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionBindingsOutboundWorker | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._entrypoint = undefined;
      this._environment = undefined;
      this._service = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._entrypoint = value.entrypoint;
      this._environment = value.environment;
      this._service = value.service;
    }
  }

  // entrypoint - computed: false, optional: true, required: false
  private _entrypoint?: string; 
  public get entrypoint() {
    return this.getStringAttribute('entrypoint');
  }
  public set entrypoint(value: string) {
    this._entrypoint = value;
  }
  public resetEntrypoint() {
    this._entrypoint = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get entrypointInput() {
    return this._entrypoint;
  }

  // environment - computed: false, optional: true, required: false
  private _environment?: string; 
  public get environment() {
    return this.getStringAttribute('environment');
  }
  public set environment(value: string) {
    this._environment = value;
  }
  public resetEnvironment() {
    this._environment = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get environmentInput() {
    return this._environment;
  }

  // service - computed: false, optional: true, required: false
  private _service?: string; 
  public get service() {
    return this.getStringAttribute('service');
  }
  public set service(value: string) {
    this._service = value;
  }
  public resetService() {
    this._service = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get serviceInput() {
    return this._service;
  }
}
export interface WorkerVersionBindingsOutbound {
  /**
  * Pass information from the Dispatch Worker to the Outbound Worker through the parameters.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#params WorkerVersion#params}
  */
  readonly params?: WorkerVersionBindingsOutboundParams[] | cdktf.IResolvable;
  /**
  * Outbound worker.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#worker WorkerVersion#worker}
  */
  readonly worker?: WorkerVersionBindingsOutboundWorker;
}

export function workerVersionBindingsOutboundToTerraform(struct?: WorkerVersionBindingsOutbound | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    params: cdktf.listMapper(workerVersionBindingsOutboundParamsToTerraform, false)(struct!.params),
    worker: workerVersionBindingsOutboundWorkerToTerraform(struct!.worker),
  }
}


export function workerVersionBindingsOutboundToHclTerraform(struct?: WorkerVersionBindingsOutbound | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    params: {
      value: cdktf.listMapperHcl(workerVersionBindingsOutboundParamsToHclTerraform, false)(struct!.params),
      isBlock: true,
      type: "list",
      storageClassType: "WorkerVersionBindingsOutboundParamsList",
    },
    worker: {
      value: workerVersionBindingsOutboundWorkerToHclTerraform(struct!.worker),
      isBlock: true,
      type: "struct",
      storageClassType: "WorkerVersionBindingsOutboundWorker",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class WorkerVersionBindingsOutboundOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): WorkerVersionBindingsOutbound | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._params?.internalValue !== undefined) {
      hasAnyValues = true;
      internalValueResult.params = this._params?.internalValue;
    }
    if (this._worker?.internalValue !== undefined) {
      hasAnyValues = true;
      internalValueResult.worker = this._worker?.internalValue;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionBindingsOutbound | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._params.internalValue = undefined;
      this._worker.internalValue = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._params.internalValue = value.params;
      this._worker.internalValue = value.worker;
    }
  }

  // params - computed: false, optional: true, required: false
  private _params = new WorkerVersionBindingsOutboundParamsList(this, "params", false);
  public get params() {
    return this._params;
  }
  public putParams(value: WorkerVersionBindingsOutboundParams[] | cdktf.IResolvable) {
    this._params.internalValue = value;
  }
  public resetParams() {
    this._params.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get paramsInput() {
    return this._params.internalValue;
  }

  // worker - computed: false, optional: true, required: false
  private _worker = new WorkerVersionBindingsOutboundWorkerOutputReference(this, "worker");
  public get worker() {
    return this._worker;
  }
  public putWorker(value: WorkerVersionBindingsOutboundWorker) {
    this._worker.internalValue = value;
  }
  public resetWorker() {
    this._worker.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get workerInput() {
    return this._worker.internalValue;
  }
}
export interface WorkerVersionBindingsSimple {
  /**
  * The limit (requests per period).
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#limit WorkerVersion#limit}
  */
  readonly limit: number;
  /**
  * Duration in seconds to apply the mitigation action after the rate limit is exceeded. Valid values are 0 (disabled), 10, or multiples of 60 up to 86400. Must be greater than or equal to the period when non-zero.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#mitigation_timeout WorkerVersion#mitigation_timeout}
  */
  readonly mitigationTimeout?: number;
  /**
  * The period in seconds.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#period WorkerVersion#period}
  */
  readonly period: number;
}

export function workerVersionBindingsSimpleToTerraform(struct?: WorkerVersionBindingsSimple | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    limit: cdktf.numberToTerraform(struct!.limit),
    mitigation_timeout: cdktf.numberToTerraform(struct!.mitigationTimeout),
    period: cdktf.numberToTerraform(struct!.period),
  }
}


export function workerVersionBindingsSimpleToHclTerraform(struct?: WorkerVersionBindingsSimple | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    limit: {
      value: cdktf.numberToHclTerraform(struct!.limit),
      isBlock: false,
      type: "simple",
      storageClassType: "number",
    },
    mitigation_timeout: {
      value: cdktf.numberToHclTerraform(struct!.mitigationTimeout),
      isBlock: false,
      type: "simple",
      storageClassType: "number",
    },
    period: {
      value: cdktf.numberToHclTerraform(struct!.period),
      isBlock: false,
      type: "simple",
      storageClassType: "number",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class WorkerVersionBindingsSimpleOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): WorkerVersionBindingsSimple | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._limit !== undefined) {
      hasAnyValues = true;
      internalValueResult.limit = this._limit;
    }
    if (this._mitigationTimeout !== undefined) {
      hasAnyValues = true;
      internalValueResult.mitigationTimeout = this._mitigationTimeout;
    }
    if (this._period !== undefined) {
      hasAnyValues = true;
      internalValueResult.period = this._period;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionBindingsSimple | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._limit = undefined;
      this._mitigationTimeout = undefined;
      this._period = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._limit = value.limit;
      this._mitigationTimeout = value.mitigationTimeout;
      this._period = value.period;
    }
  }

  // limit - computed: false, optional: false, required: true
  private _limit?: number; 
  public get limit() {
    return this.getNumberAttribute('limit');
  }
  public set limit(value: number) {
    this._limit = value;
  }
  // Temporarily expose input value. Use with caution.
  public get limitInput() {
    return this._limit;
  }

  // mitigation_timeout - computed: false, optional: true, required: false
  private _mitigationTimeout?: number; 
  public get mitigationTimeout() {
    return this.getNumberAttribute('mitigation_timeout');
  }
  public set mitigationTimeout(value: number) {
    this._mitigationTimeout = value;
  }
  public resetMitigationTimeout() {
    this._mitigationTimeout = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get mitigationTimeoutInput() {
    return this._mitigationTimeout;
  }

  // period - computed: false, optional: false, required: true
  private _period?: number; 
  public get period() {
    return this.getNumberAttribute('period');
  }
  public set period(value: number) {
    this._period = value;
  }
  // Temporarily expose input value. Use with caution.
  public get periodInput() {
    return this._period;
  }
}
export interface WorkerVersionBindings {
  /**
  * For `type: secret_key`: Algorithm-specific key parameters. [Learn more](https://developer.mozilla.org/en-US/docs/Web/API/SubtleCrypto/importKey#algorithm).
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#algorithm WorkerVersion#algorithm}
  */
  readonly algorithm?: string;
  /**
  * For `type: send_email`: List of allowed destination addresses.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#allowed_destination_addresses WorkerVersion#allowed_destination_addresses}
  */
  readonly allowedDestinationAddresses?: string[];
  /**
  * For `type: send_email`: List of allowed sender addresses.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#allowed_sender_addresses WorkerVersion#allowed_sender_addresses}
  */
  readonly allowedSenderAddresses?: string[];
  /**
  * For `type: flagship`: ID of the Flagship app to bind to for feature flag evaluation.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#app_id WorkerVersion#app_id}
  */
  readonly appId?: string;
  /**
  * For `type: r2_bucket`: R2 bucket to bind to.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#bucket_name WorkerVersion#bucket_name}
  */
  readonly bucketName?: string;
  /**
  * For `type: mtls_certificate`: Identifier of the certificate to bind to.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#certificate_id WorkerVersion#certificate_id}
  */
  readonly certificateId?: string;
  /**
  * For `type: durable_object_namespace`: The exported class name of the Durable Object.
  * 
  * For `type: workflow`: Class name of the Workflow. Should only be provided if the Workflow belongs to this script.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#class_name WorkerVersion#class_name}
  */
  readonly className?: string;
  /**
  * For `type: d1`: Identifier of the D1 database to bind to.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#database_id WorkerVersion#database_id}
  */
  readonly databaseId?: string;
  /**
  * For `type: analytics_engine`: The name of the dataset to bind to.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#dataset WorkerVersion#dataset}
  */
  readonly dataset?: string;
  /**
  * For `type: send_email`: Destination address for the email.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#destination_address WorkerVersion#destination_address}
  */
  readonly destinationAddress?: string;
  /**
  * For `type: durable_object_namespace`: The dispatch namespace the Durable Object script belongs to.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#dispatch_namespace WorkerVersion#dispatch_namespace}
  */
  readonly dispatchNamespace?: string;
  /**
  * For `type: service`: Entrypoint to invoke on the target Worker.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#entrypoint WorkerVersion#entrypoint}
  */
  readonly entrypoint?: string;
  /**
  * For `type: durable_object_namespace`: The environment of the script_name to bind to.
  * 
  * For `type: service`: Optional environment if the Worker utilizes one.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#environment WorkerVersion#environment}
  */
  readonly environment?: string;
  /**
  * For `type: secret_key`: Data format of the key. [Learn more](https://developer.mozilla.org/en-US/docs/Web/API/SubtleCrypto/importKey#format).
  * Available values: "raw", "pkcs8", "spki", "jwk".
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#format WorkerVersion#format}
  */
  readonly format?: string;
  /**
  * For `type: d1`: Identifier of the D1 database to bind to.
  * 
  * For `type: hyperdrive`: Identifier of the Hyperdrive connection to bind to.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#id WorkerVersion#id}
  *
  * Please be aware that the id field is automatically added to all resources in Terraform providers using a Terraform provider SDK version below 2.
  * If you experience problems setting this value it might not be settable. Please take a look at the provider documentation to ensure it should be settable.
  */
  readonly id?: string;
  /**
  * For `type: vpc_network`: Enables Gateway identity for the binding. Requires network_id to be "cf1:network" and cannot be combined with tunnel_id or an explicit "cf1:vnet:<UUID>" network_id.
  * Available values: "runtime-email-alpha".
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#identity WorkerVersion#identity}
  */
  readonly identity?: string;
  /**
  * For `type: vectorize`: Name of the Vectorize index to bind to.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#index_name WorkerVersion#index_name}
  */
  readonly indexName?: string;
  /**
  * For `type: ai_search`: The user-chosen instance name. Must exist at deploy time. The worker can search, chat, update, and manage items/jobs on this instance.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#instance_name WorkerVersion#instance_name}
  */
  readonly instanceName?: string;
  /**
  * For `type: json`: JSON data to use.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#json WorkerVersion#json}
  */
  readonly json?: string;
  /**
  * For `type: r2_bucket`: The [jurisdiction](https://developers.cloudflare.com/r2/reference/data-location/#jurisdictional-restrictions) of the R2 bucket.
  * Available values: "eu", "fedramp", "fedramp-high", "us".
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#jurisdiction WorkerVersion#jurisdiction}
  */
  readonly jurisdiction?: string;
  /**
  * For `type: secret_key`: Base64-encoded key data. Required if `format` is "raw", "pkcs8", or "spki".
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#key_base64 WorkerVersion#key_base64}
  */
  readonly keyBase64?: string;
  /**
  * For `type: secret_key`: Key data in [JSON Web Key](https://developer.mozilla.org/en-US/docs/Web/API/SubtleCrypto/importKey#json_web_key) format. Required if `format` is "jwk".
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#key_jwk WorkerVersion#key_jwk}
  */
  readonly keyJwk?: string;
  /**
  * For `type: ai` or `type: ai_search` or `type: ai_search_namespace` or `type: messaging` or `type: analytics_engine` or `type: artifacts` or `type: assets` or `type: browser` or `type: d1` or `type: data_blob` or `type: dispatch_namespace` or `type: durable_object_namespace` or `type: hyperdrive` or `type: images` or `type: json` or `type: kv_namespace` or `type: media` or `type: mtls_certificate` or `type: plain_text` or `type: pipelines` or `type: k2` or `type: queue` or `type: ratelimit` or `type: r2_bucket` or `type: secret_text` or `type: send_email` or `type: service` or `type: text_blob` or `type: vectorize` or `type: version_metadata` or `type: secrets_store_secret` or `type: flagship` or `type: secret_key` or `type: workflow` or `type: wasm_module` or `type: vpc_service` or `type: vpc_network` or `type: worker_loader`: A JavaScript variable name for the binding.
  * 
  * For `type: inherit`: The name of the inherited binding.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#name WorkerVersion#name}
  */
  readonly name: string;
  /**
  * For `type: ai_search`: The namespace the instance belongs to. Defaults to "default" if omitted. Customers who don't use namespaces can simply omit this field.
  * 
  * For `type: ai_search_namespace`: The user-chosen namespace name. Must exist before deploy -- Wrangler handles auto-creation on deploy failure (R2 bucket pattern). The "default" namespace is auto-created by config-api for new accounts. Grants full access (CRUD + search + chat) to all instances within the namespace.
  * 
  * For `type: messaging`: The Messaging namespace to bind to.
  * 
  * For `type: artifacts`: The Artifacts namespace exposed to the Worker in the Worker's account. Must be 2-63 characters, start with an ASCII alphanumeric character, contain only ASCII alphanumeric characters, dots, underscores, and hyphens, and must not end with a hyphen. The namespace does not need to be created before binding it.
  * 
  * For `type: dispatch_namespace`: The name of the dispatch namespace.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#namespace WorkerVersion#namespace}
  */
  readonly namespace?: string;
  /**
  * For `type: durable_object_namespace` or `type: kv_namespace`: Namespace identifier tag.
  * 
  * For `type: ratelimit`: Identifier of the rate limit namespace to bind to.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#namespace_id WorkerVersion#namespace_id}
  */
  readonly namespaceId?: string;
  /**
  * For `type: vpc_network`: Identifier of the network to bind to. Use "cf1:network" to select the account's default virtual network at runtime, or "cf1:vnet:<UUID>" to select an explicit virtual network in the Worker's account. Mutually exclusive with tunnel_id.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#network_id WorkerVersion#network_id}
  */
  readonly networkId?: string;
  /**
  * For `type: inherit`: The old name of the inherited binding. If set, the binding will be renamed from `old_name` to `name` in the new version. If not set, the binding will keep the same name between versions.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#old_name WorkerVersion#old_name}
  */
  readonly oldName?: string;
  /**
  * For `type: dispatch_namespace`: Outbound worker.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#outbound WorkerVersion#outbound}
  */
  readonly outbound?: WorkerVersionBindingsOutbound;
  /**
  * For `type: data_blob`: The name of the file containing the data content. Only accepted for `service worker syntax` Workers.
  * 
  * For `type: text_blob`: The name of the file containing the text content. Only accepted for `service worker syntax` Workers.
  * 
  * For `type: wasm_module`: The name of the file containing the WebAssembly module content. Only accepted for `service worker syntax` Workers.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#part WorkerVersion#part}
  */
  readonly part?: string;
  /**
  * For `type: pipelines`: Name of the Pipeline to bind to.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#pipeline WorkerVersion#pipeline}
  */
  readonly pipeline?: string;
  /**
  * For `type: queue`: Name of the Queue to bind to.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#queue_name WorkerVersion#queue_name}
  */
  readonly queueName?: string;
  /**
  * For `type: durable_object_namespace`: The script where the Durable Object is defined, if it is external to this Worker.
  * 
  * For `type: workflow`: Script name that contains the Workflow. If not provided, defaults to this script name.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#script_name WorkerVersion#script_name}
  */
  readonly scriptName?: string;
  /**
  * For `type: secrets_store_secret`: Name of the secret in the store.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#secret_name WorkerVersion#secret_name}
  */
  readonly secretName?: string;
  /**
  * For `type: service`: Name of Worker to bind to.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#service WorkerVersion#service}
  */
  readonly service?: string;
  /**
  * For `type: vpc_service`: Identifier of the VPC service to bind to.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#service_id WorkerVersion#service_id}
  */
  readonly serviceId?: string;
  /**
  * For `type: ratelimit`: The rate limit configuration.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#simple WorkerVersion#simple}
  */
  readonly simple?: WorkerVersionBindingsSimple;
  /**
  * For `type: secrets_store_secret`: ID of the store containing the secret.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#store_id WorkerVersion#store_id}
  */
  readonly storeId?: string;
  /**
  * For `type: k2`: ID of a K2 stream owned by the account deploying the Worker.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#stream WorkerVersion#stream}
  */
  readonly stream?: string;
  /**
  * For `type: plain_text`: The text value to use.
  * 
  * For `type: secret_text`: The secret value to use.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#text WorkerVersion#text}
  */
  readonly text?: string;
  /**
  * For `type: vpc_network`: UUID of the Cloudflare Tunnel to bind to. Mutually exclusive with network_id.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#tunnel_id WorkerVersion#tunnel_id}
  */
  readonly tunnelId?: string;
  /**
  * The kind of resource that the binding provides.
  * Available values: "ai", "ai_search", "ai_search_namespace", "messaging", "analytics_engine", "artifacts", "assets", "browser", "d1", "data_blob", "dispatch_namespace", "durable_object_namespace", "hyperdrive", "inherit", "images", "json", "kv_namespace", "media", "mtls_certificate", "plain_text", "pipelines", "k2", "queue", "ratelimit", "r2_bucket", "secret_text", "send_email", "service", "text_blob", "vectorize", "version_metadata", "secrets_store_secret", "flagship", "secret_key", "workflow", "wasm_module", "vpc_service", "vpc_network", "worker_loader".
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#type WorkerVersion#type}
  */
  readonly type: string;
  /**
  * For `type: secret_key`: Allowed operations with the key. [Learn more](https://developer.mozilla.org/en-US/docs/Web/API/SubtleCrypto/importKey#keyUsages).
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#usages WorkerVersion#usages}
  */
  readonly usages?: string[];
  /**
  * For `type: inherit`: Identifier for the version to inherit the binding from. This can be a version ID, or the literal "latest" to inherit from the most recently uploaded version, which may not be the deployed version. Defaults to "latest". Only the Workers API version endpoints under `/accounts/{account_id}/workers/workers/{worker_id}/versions` accept a version ID. Other endpoints, including script upload and script version upload, accept only "latest" and reject a version ID with error 10057.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#version_id WorkerVersion#version_id}
  */
  readonly versionId?: string;
  /**
  * For `type: workflow`: Name of the Workflow to bind to.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#workflow_name WorkerVersion#workflow_name}
  */
  readonly workflowName?: string;
}

export function workerVersionBindingsToTerraform(struct?: WorkerVersionBindings | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    algorithm: cdktf.stringToTerraform(struct!.algorithm),
    allowed_destination_addresses: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.allowedDestinationAddresses),
    allowed_sender_addresses: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.allowedSenderAddresses),
    app_id: cdktf.stringToTerraform(struct!.appId),
    bucket_name: cdktf.stringToTerraform(struct!.bucketName),
    certificate_id: cdktf.stringToTerraform(struct!.certificateId),
    class_name: cdktf.stringToTerraform(struct!.className),
    database_id: cdktf.stringToTerraform(struct!.databaseId),
    dataset: cdktf.stringToTerraform(struct!.dataset),
    destination_address: cdktf.stringToTerraform(struct!.destinationAddress),
    dispatch_namespace: cdktf.stringToTerraform(struct!.dispatchNamespace),
    entrypoint: cdktf.stringToTerraform(struct!.entrypoint),
    environment: cdktf.stringToTerraform(struct!.environment),
    format: cdktf.stringToTerraform(struct!.format),
    id: cdktf.stringToTerraform(struct!.id),
    identity: cdktf.stringToTerraform(struct!.identity),
    index_name: cdktf.stringToTerraform(struct!.indexName),
    instance_name: cdktf.stringToTerraform(struct!.instanceName),
    json: cdktf.stringToTerraform(struct!.json),
    jurisdiction: cdktf.stringToTerraform(struct!.jurisdiction),
    key_base64: cdktf.stringToTerraform(struct!.keyBase64),
    key_jwk: cdktf.stringToTerraform(struct!.keyJwk),
    name: cdktf.stringToTerraform(struct!.name),
    namespace: cdktf.stringToTerraform(struct!.namespace),
    namespace_id: cdktf.stringToTerraform(struct!.namespaceId),
    network_id: cdktf.stringToTerraform(struct!.networkId),
    old_name: cdktf.stringToTerraform(struct!.oldName),
    outbound: workerVersionBindingsOutboundToTerraform(struct!.outbound),
    part: cdktf.stringToTerraform(struct!.part),
    pipeline: cdktf.stringToTerraform(struct!.pipeline),
    queue_name: cdktf.stringToTerraform(struct!.queueName),
    script_name: cdktf.stringToTerraform(struct!.scriptName),
    secret_name: cdktf.stringToTerraform(struct!.secretName),
    service: cdktf.stringToTerraform(struct!.service),
    service_id: cdktf.stringToTerraform(struct!.serviceId),
    simple: workerVersionBindingsSimpleToTerraform(struct!.simple),
    store_id: cdktf.stringToTerraform(struct!.storeId),
    stream: cdktf.stringToTerraform(struct!.stream),
    text: cdktf.stringToTerraform(struct!.text),
    tunnel_id: cdktf.stringToTerraform(struct!.tunnelId),
    type: cdktf.stringToTerraform(struct!.type),
    usages: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.usages),
    version_id: cdktf.stringToTerraform(struct!.versionId),
    workflow_name: cdktf.stringToTerraform(struct!.workflowName),
  }
}


export function workerVersionBindingsToHclTerraform(struct?: WorkerVersionBindings | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    algorithm: {
      value: cdktf.stringToHclTerraform(struct!.algorithm),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    allowed_destination_addresses: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.allowedDestinationAddresses),
      isBlock: false,
      type: "list",
      storageClassType: "stringList",
    },
    allowed_sender_addresses: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.allowedSenderAddresses),
      isBlock: false,
      type: "list",
      storageClassType: "stringList",
    },
    app_id: {
      value: cdktf.stringToHclTerraform(struct!.appId),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    bucket_name: {
      value: cdktf.stringToHclTerraform(struct!.bucketName),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    certificate_id: {
      value: cdktf.stringToHclTerraform(struct!.certificateId),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    class_name: {
      value: cdktf.stringToHclTerraform(struct!.className),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    database_id: {
      value: cdktf.stringToHclTerraform(struct!.databaseId),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    dataset: {
      value: cdktf.stringToHclTerraform(struct!.dataset),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    destination_address: {
      value: cdktf.stringToHclTerraform(struct!.destinationAddress),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    dispatch_namespace: {
      value: cdktf.stringToHclTerraform(struct!.dispatchNamespace),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    entrypoint: {
      value: cdktf.stringToHclTerraform(struct!.entrypoint),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    environment: {
      value: cdktf.stringToHclTerraform(struct!.environment),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    format: {
      value: cdktf.stringToHclTerraform(struct!.format),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    id: {
      value: cdktf.stringToHclTerraform(struct!.id),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    identity: {
      value: cdktf.stringToHclTerraform(struct!.identity),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    index_name: {
      value: cdktf.stringToHclTerraform(struct!.indexName),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    instance_name: {
      value: cdktf.stringToHclTerraform(struct!.instanceName),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    json: {
      value: cdktf.stringToHclTerraform(struct!.json),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    jurisdiction: {
      value: cdktf.stringToHclTerraform(struct!.jurisdiction),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    key_base64: {
      value: cdktf.stringToHclTerraform(struct!.keyBase64),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    key_jwk: {
      value: cdktf.stringToHclTerraform(struct!.keyJwk),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    name: {
      value: cdktf.stringToHclTerraform(struct!.name),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    namespace: {
      value: cdktf.stringToHclTerraform(struct!.namespace),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    namespace_id: {
      value: cdktf.stringToHclTerraform(struct!.namespaceId),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    network_id: {
      value: cdktf.stringToHclTerraform(struct!.networkId),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    old_name: {
      value: cdktf.stringToHclTerraform(struct!.oldName),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    outbound: {
      value: workerVersionBindingsOutboundToHclTerraform(struct!.outbound),
      isBlock: true,
      type: "struct",
      storageClassType: "WorkerVersionBindingsOutbound",
    },
    part: {
      value: cdktf.stringToHclTerraform(struct!.part),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    pipeline: {
      value: cdktf.stringToHclTerraform(struct!.pipeline),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    queue_name: {
      value: cdktf.stringToHclTerraform(struct!.queueName),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    script_name: {
      value: cdktf.stringToHclTerraform(struct!.scriptName),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    secret_name: {
      value: cdktf.stringToHclTerraform(struct!.secretName),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    service: {
      value: cdktf.stringToHclTerraform(struct!.service),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    service_id: {
      value: cdktf.stringToHclTerraform(struct!.serviceId),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    simple: {
      value: workerVersionBindingsSimpleToHclTerraform(struct!.simple),
      isBlock: true,
      type: "struct",
      storageClassType: "WorkerVersionBindingsSimple",
    },
    store_id: {
      value: cdktf.stringToHclTerraform(struct!.storeId),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    stream: {
      value: cdktf.stringToHclTerraform(struct!.stream),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    text: {
      value: cdktf.stringToHclTerraform(struct!.text),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    tunnel_id: {
      value: cdktf.stringToHclTerraform(struct!.tunnelId),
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
    usages: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.usages),
      isBlock: false,
      type: "set",
      storageClassType: "stringList",
    },
    version_id: {
      value: cdktf.stringToHclTerraform(struct!.versionId),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    workflow_name: {
      value: cdktf.stringToHclTerraform(struct!.workflowName),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class WorkerVersionBindingsOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): WorkerVersionBindings | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._algorithm !== undefined) {
      hasAnyValues = true;
      internalValueResult.algorithm = this._algorithm;
    }
    if (this._allowedDestinationAddresses !== undefined) {
      hasAnyValues = true;
      internalValueResult.allowedDestinationAddresses = this._allowedDestinationAddresses;
    }
    if (this._allowedSenderAddresses !== undefined) {
      hasAnyValues = true;
      internalValueResult.allowedSenderAddresses = this._allowedSenderAddresses;
    }
    if (this._appId !== undefined) {
      hasAnyValues = true;
      internalValueResult.appId = this._appId;
    }
    if (this._bucketName !== undefined) {
      hasAnyValues = true;
      internalValueResult.bucketName = this._bucketName;
    }
    if (this._certificateId !== undefined) {
      hasAnyValues = true;
      internalValueResult.certificateId = this._certificateId;
    }
    if (this._className !== undefined) {
      hasAnyValues = true;
      internalValueResult.className = this._className;
    }
    if (this._databaseId !== undefined) {
      hasAnyValues = true;
      internalValueResult.databaseId = this._databaseId;
    }
    if (this._dataset !== undefined) {
      hasAnyValues = true;
      internalValueResult.dataset = this._dataset;
    }
    if (this._destinationAddress !== undefined) {
      hasAnyValues = true;
      internalValueResult.destinationAddress = this._destinationAddress;
    }
    if (this._dispatchNamespace !== undefined) {
      hasAnyValues = true;
      internalValueResult.dispatchNamespace = this._dispatchNamespace;
    }
    if (this._entrypoint !== undefined) {
      hasAnyValues = true;
      internalValueResult.entrypoint = this._entrypoint;
    }
    if (this._environment !== undefined) {
      hasAnyValues = true;
      internalValueResult.environment = this._environment;
    }
    if (this._format !== undefined) {
      hasAnyValues = true;
      internalValueResult.format = this._format;
    }
    if (this._id !== undefined) {
      hasAnyValues = true;
      internalValueResult.id = this._id;
    }
    if (this._identity !== undefined) {
      hasAnyValues = true;
      internalValueResult.identity = this._identity;
    }
    if (this._indexName !== undefined) {
      hasAnyValues = true;
      internalValueResult.indexName = this._indexName;
    }
    if (this._instanceName !== undefined) {
      hasAnyValues = true;
      internalValueResult.instanceName = this._instanceName;
    }
    if (this._json !== undefined) {
      hasAnyValues = true;
      internalValueResult.json = this._json;
    }
    if (this._jurisdiction !== undefined) {
      hasAnyValues = true;
      internalValueResult.jurisdiction = this._jurisdiction;
    }
    if (this._keyBase64 !== undefined) {
      hasAnyValues = true;
      internalValueResult.keyBase64 = this._keyBase64;
    }
    if (this._keyJwk !== undefined) {
      hasAnyValues = true;
      internalValueResult.keyJwk = this._keyJwk;
    }
    if (this._name !== undefined) {
      hasAnyValues = true;
      internalValueResult.name = this._name;
    }
    if (this._namespace !== undefined) {
      hasAnyValues = true;
      internalValueResult.namespace = this._namespace;
    }
    if (this._namespaceId !== undefined) {
      hasAnyValues = true;
      internalValueResult.namespaceId = this._namespaceId;
    }
    if (this._networkId !== undefined) {
      hasAnyValues = true;
      internalValueResult.networkId = this._networkId;
    }
    if (this._oldName !== undefined) {
      hasAnyValues = true;
      internalValueResult.oldName = this._oldName;
    }
    if (this._outbound?.internalValue !== undefined) {
      hasAnyValues = true;
      internalValueResult.outbound = this._outbound?.internalValue;
    }
    if (this._part !== undefined) {
      hasAnyValues = true;
      internalValueResult.part = this._part;
    }
    if (this._pipeline !== undefined) {
      hasAnyValues = true;
      internalValueResult.pipeline = this._pipeline;
    }
    if (this._queueName !== undefined) {
      hasAnyValues = true;
      internalValueResult.queueName = this._queueName;
    }
    if (this._scriptName !== undefined) {
      hasAnyValues = true;
      internalValueResult.scriptName = this._scriptName;
    }
    if (this._secretName !== undefined) {
      hasAnyValues = true;
      internalValueResult.secretName = this._secretName;
    }
    if (this._service !== undefined) {
      hasAnyValues = true;
      internalValueResult.service = this._service;
    }
    if (this._serviceId !== undefined) {
      hasAnyValues = true;
      internalValueResult.serviceId = this._serviceId;
    }
    if (this._simple?.internalValue !== undefined) {
      hasAnyValues = true;
      internalValueResult.simple = this._simple?.internalValue;
    }
    if (this._storeId !== undefined) {
      hasAnyValues = true;
      internalValueResult.storeId = this._storeId;
    }
    if (this._stream !== undefined) {
      hasAnyValues = true;
      internalValueResult.stream = this._stream;
    }
    if (this._text !== undefined) {
      hasAnyValues = true;
      internalValueResult.text = this._text;
    }
    if (this._tunnelId !== undefined) {
      hasAnyValues = true;
      internalValueResult.tunnelId = this._tunnelId;
    }
    if (this._type !== undefined) {
      hasAnyValues = true;
      internalValueResult.type = this._type;
    }
    if (this._usages !== undefined) {
      hasAnyValues = true;
      internalValueResult.usages = this._usages;
    }
    if (this._versionId !== undefined) {
      hasAnyValues = true;
      internalValueResult.versionId = this._versionId;
    }
    if (this._workflowName !== undefined) {
      hasAnyValues = true;
      internalValueResult.workflowName = this._workflowName;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionBindings | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._algorithm = undefined;
      this._allowedDestinationAddresses = undefined;
      this._allowedSenderAddresses = undefined;
      this._appId = undefined;
      this._bucketName = undefined;
      this._certificateId = undefined;
      this._className = undefined;
      this._databaseId = undefined;
      this._dataset = undefined;
      this._destinationAddress = undefined;
      this._dispatchNamespace = undefined;
      this._entrypoint = undefined;
      this._environment = undefined;
      this._format = undefined;
      this._id = undefined;
      this._identity = undefined;
      this._indexName = undefined;
      this._instanceName = undefined;
      this._json = undefined;
      this._jurisdiction = undefined;
      this._keyBase64 = undefined;
      this._keyJwk = undefined;
      this._name = undefined;
      this._namespace = undefined;
      this._namespaceId = undefined;
      this._networkId = undefined;
      this._oldName = undefined;
      this._outbound.internalValue = undefined;
      this._part = undefined;
      this._pipeline = undefined;
      this._queueName = undefined;
      this._scriptName = undefined;
      this._secretName = undefined;
      this._service = undefined;
      this._serviceId = undefined;
      this._simple.internalValue = undefined;
      this._storeId = undefined;
      this._stream = undefined;
      this._text = undefined;
      this._tunnelId = undefined;
      this._type = undefined;
      this._usages = undefined;
      this._versionId = undefined;
      this._workflowName = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._algorithm = value.algorithm;
      this._allowedDestinationAddresses = value.allowedDestinationAddresses;
      this._allowedSenderAddresses = value.allowedSenderAddresses;
      this._appId = value.appId;
      this._bucketName = value.bucketName;
      this._certificateId = value.certificateId;
      this._className = value.className;
      this._databaseId = value.databaseId;
      this._dataset = value.dataset;
      this._destinationAddress = value.destinationAddress;
      this._dispatchNamespace = value.dispatchNamespace;
      this._entrypoint = value.entrypoint;
      this._environment = value.environment;
      this._format = value.format;
      this._id = value.id;
      this._identity = value.identity;
      this._indexName = value.indexName;
      this._instanceName = value.instanceName;
      this._json = value.json;
      this._jurisdiction = value.jurisdiction;
      this._keyBase64 = value.keyBase64;
      this._keyJwk = value.keyJwk;
      this._name = value.name;
      this._namespace = value.namespace;
      this._namespaceId = value.namespaceId;
      this._networkId = value.networkId;
      this._oldName = value.oldName;
      this._outbound.internalValue = value.outbound;
      this._part = value.part;
      this._pipeline = value.pipeline;
      this._queueName = value.queueName;
      this._scriptName = value.scriptName;
      this._secretName = value.secretName;
      this._service = value.service;
      this._serviceId = value.serviceId;
      this._simple.internalValue = value.simple;
      this._storeId = value.storeId;
      this._stream = value.stream;
      this._text = value.text;
      this._tunnelId = value.tunnelId;
      this._type = value.type;
      this._usages = value.usages;
      this._versionId = value.versionId;
      this._workflowName = value.workflowName;
    }
  }

  // algorithm - computed: false, optional: true, required: false
  private _algorithm?: string; 
  public get algorithm() {
    return this.getStringAttribute('algorithm');
  }
  public set algorithm(value: string) {
    this._algorithm = value;
  }
  public resetAlgorithm() {
    this._algorithm = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get algorithmInput() {
    return this._algorithm;
  }

  // allowed_destination_addresses - computed: false, optional: true, required: false
  private _allowedDestinationAddresses?: string[]; 
  public get allowedDestinationAddresses() {
    return this.getListAttribute('allowed_destination_addresses');
  }
  public set allowedDestinationAddresses(value: string[]) {
    this._allowedDestinationAddresses = value;
  }
  public resetAllowedDestinationAddresses() {
    this._allowedDestinationAddresses = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get allowedDestinationAddressesInput() {
    return this._allowedDestinationAddresses;
  }

  // allowed_sender_addresses - computed: false, optional: true, required: false
  private _allowedSenderAddresses?: string[]; 
  public get allowedSenderAddresses() {
    return this.getListAttribute('allowed_sender_addresses');
  }
  public set allowedSenderAddresses(value: string[]) {
    this._allowedSenderAddresses = value;
  }
  public resetAllowedSenderAddresses() {
    this._allowedSenderAddresses = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get allowedSenderAddressesInput() {
    return this._allowedSenderAddresses;
  }

  // app_id - computed: false, optional: true, required: false
  private _appId?: string; 
  public get appId() {
    return this.getStringAttribute('app_id');
  }
  public set appId(value: string) {
    this._appId = value;
  }
  public resetAppId() {
    this._appId = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get appIdInput() {
    return this._appId;
  }

  // bucket_name - computed: false, optional: true, required: false
  private _bucketName?: string; 
  public get bucketName() {
    return this.getStringAttribute('bucket_name');
  }
  public set bucketName(value: string) {
    this._bucketName = value;
  }
  public resetBucketName() {
    this._bucketName = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get bucketNameInput() {
    return this._bucketName;
  }

  // certificate_id - computed: false, optional: true, required: false
  private _certificateId?: string; 
  public get certificateId() {
    return this.getStringAttribute('certificate_id');
  }
  public set certificateId(value: string) {
    this._certificateId = value;
  }
  public resetCertificateId() {
    this._certificateId = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get certificateIdInput() {
    return this._certificateId;
  }

  // class_name - computed: true, optional: true, required: false
  private _className?: string; 
  public get className() {
    return this.getStringAttribute('class_name');
  }
  public set className(value: string) {
    this._className = value;
  }
  public resetClassName() {
    this._className = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get classNameInput() {
    return this._className;
  }

  // database_id - computed: true, optional: true, required: false
  private _databaseId?: string; 
  public get databaseId() {
    return this.getStringAttribute('database_id');
  }
  public set databaseId(value: string) {
    this._databaseId = value;
  }
  public resetDatabaseId() {
    this._databaseId = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get databaseIdInput() {
    return this._databaseId;
  }

  // dataset - computed: false, optional: true, required: false
  private _dataset?: string; 
  public get dataset() {
    return this.getStringAttribute('dataset');
  }
  public set dataset(value: string) {
    this._dataset = value;
  }
  public resetDataset() {
    this._dataset = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get datasetInput() {
    return this._dataset;
  }

  // destination_address - computed: false, optional: true, required: false
  private _destinationAddress?: string; 
  public get destinationAddress() {
    return this.getStringAttribute('destination_address');
  }
  public set destinationAddress(value: string) {
    this._destinationAddress = value;
  }
  public resetDestinationAddress() {
    this._destinationAddress = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get destinationAddressInput() {
    return this._destinationAddress;
  }

  // dispatch_namespace - computed: false, optional: true, required: false
  private _dispatchNamespace?: string; 
  public get dispatchNamespace() {
    return this.getStringAttribute('dispatch_namespace');
  }
  public set dispatchNamespace(value: string) {
    this._dispatchNamespace = value;
  }
  public resetDispatchNamespace() {
    this._dispatchNamespace = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get dispatchNamespaceInput() {
    return this._dispatchNamespace;
  }

  // entrypoint - computed: false, optional: true, required: false
  private _entrypoint?: string; 
  public get entrypoint() {
    return this.getStringAttribute('entrypoint');
  }
  public set entrypoint(value: string) {
    this._entrypoint = value;
  }
  public resetEntrypoint() {
    this._entrypoint = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get entrypointInput() {
    return this._entrypoint;
  }

  // environment - computed: true, optional: true, required: false
  private _environment?: string; 
  public get environment() {
    return this.getStringAttribute('environment');
  }
  public set environment(value: string) {
    this._environment = value;
  }
  public resetEnvironment() {
    this._environment = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get environmentInput() {
    return this._environment;
  }

  // format - computed: false, optional: true, required: false
  private _format?: string; 
  public get format() {
    return this.getStringAttribute('format');
  }
  public set format(value: string) {
    this._format = value;
  }
  public resetFormat() {
    this._format = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get formatInput() {
    return this._format;
  }

  // id - computed: false, optional: true, required: false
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

  // identity - computed: false, optional: true, required: false
  private _identity?: string; 
  public get identity() {
    return this.getStringAttribute('identity');
  }
  public set identity(value: string) {
    this._identity = value;
  }
  public resetIdentity() {
    this._identity = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get identityInput() {
    return this._identity;
  }

  // index_name - computed: false, optional: true, required: false
  private _indexName?: string; 
  public get indexName() {
    return this.getStringAttribute('index_name');
  }
  public set indexName(value: string) {
    this._indexName = value;
  }
  public resetIndexName() {
    this._indexName = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get indexNameInput() {
    return this._indexName;
  }

  // instance_name - computed: false, optional: true, required: false
  private _instanceName?: string; 
  public get instanceName() {
    return this.getStringAttribute('instance_name');
  }
  public set instanceName(value: string) {
    this._instanceName = value;
  }
  public resetInstanceName() {
    this._instanceName = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get instanceNameInput() {
    return this._instanceName;
  }

  // json - computed: false, optional: true, required: false
  private _json?: string; 
  public get json() {
    return this.getStringAttribute('json');
  }
  public set json(value: string) {
    this._json = value;
  }
  public resetJson() {
    this._json = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get jsonInput() {
    return this._json;
  }

  // jurisdiction - computed: false, optional: true, required: false
  private _jurisdiction?: string; 
  public get jurisdiction() {
    return this.getStringAttribute('jurisdiction');
  }
  public set jurisdiction(value: string) {
    this._jurisdiction = value;
  }
  public resetJurisdiction() {
    this._jurisdiction = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get jurisdictionInput() {
    return this._jurisdiction;
  }

  // key_base64 - computed: false, optional: true, required: false
  private _keyBase64?: string; 
  public get keyBase64() {
    return this.getStringAttribute('key_base64');
  }
  public set keyBase64(value: string) {
    this._keyBase64 = value;
  }
  public resetKeyBase64() {
    this._keyBase64 = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get keyBase64Input() {
    return this._keyBase64;
  }

  // key_jwk - computed: false, optional: true, required: false
  private _keyJwk?: string; 
  public get keyJwk() {
    return this.getStringAttribute('key_jwk');
  }
  public set keyJwk(value: string) {
    this._keyJwk = value;
  }
  public resetKeyJwk() {
    this._keyJwk = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get keyJwkInput() {
    return this._keyJwk;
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

  // namespace - computed: false, optional: true, required: false
  private _namespace?: string; 
  public get namespace() {
    return this.getStringAttribute('namespace');
  }
  public set namespace(value: string) {
    this._namespace = value;
  }
  public resetNamespace() {
    this._namespace = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get namespaceInput() {
    return this._namespace;
  }

  // namespace_id - computed: true, optional: true, required: false
  private _namespaceId?: string; 
  public get namespaceId() {
    return this.getStringAttribute('namespace_id');
  }
  public set namespaceId(value: string) {
    this._namespaceId = value;
  }
  public resetNamespaceId() {
    this._namespaceId = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get namespaceIdInput() {
    return this._namespaceId;
  }

  // network_id - computed: false, optional: true, required: false
  private _networkId?: string; 
  public get networkId() {
    return this.getStringAttribute('network_id');
  }
  public set networkId(value: string) {
    this._networkId = value;
  }
  public resetNetworkId() {
    this._networkId = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get networkIdInput() {
    return this._networkId;
  }

  // old_name - computed: false, optional: true, required: false
  private _oldName?: string; 
  public get oldName() {
    return this.getStringAttribute('old_name');
  }
  public set oldName(value: string) {
    this._oldName = value;
  }
  public resetOldName() {
    this._oldName = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get oldNameInput() {
    return this._oldName;
  }

  // outbound - computed: false, optional: true, required: false
  private _outbound = new WorkerVersionBindingsOutboundOutputReference(this, "outbound");
  public get outbound() {
    return this._outbound;
  }
  public putOutbound(value: WorkerVersionBindingsOutbound) {
    this._outbound.internalValue = value;
  }
  public resetOutbound() {
    this._outbound.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get outboundInput() {
    return this._outbound.internalValue;
  }

  // part - computed: false, optional: true, required: false
  private _part?: string; 
  public get part() {
    return this.getStringAttribute('part');
  }
  public set part(value: string) {
    this._part = value;
  }
  public resetPart() {
    this._part = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get partInput() {
    return this._part;
  }

  // pipeline - computed: false, optional: true, required: false
  private _pipeline?: string; 
  public get pipeline() {
    return this.getStringAttribute('pipeline');
  }
  public set pipeline(value: string) {
    this._pipeline = value;
  }
  public resetPipeline() {
    this._pipeline = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get pipelineInput() {
    return this._pipeline;
  }

  // queue_name - computed: false, optional: true, required: false
  private _queueName?: string; 
  public get queueName() {
    return this.getStringAttribute('queue_name');
  }
  public set queueName(value: string) {
    this._queueName = value;
  }
  public resetQueueName() {
    this._queueName = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get queueNameInput() {
    return this._queueName;
  }

  // script_name - computed: true, optional: true, required: false
  private _scriptName?: string; 
  public get scriptName() {
    return this.getStringAttribute('script_name');
  }
  public set scriptName(value: string) {
    this._scriptName = value;
  }
  public resetScriptName() {
    this._scriptName = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get scriptNameInput() {
    return this._scriptName;
  }

  // secret_name - computed: false, optional: true, required: false
  private _secretName?: string; 
  public get secretName() {
    return this.getStringAttribute('secret_name');
  }
  public set secretName(value: string) {
    this._secretName = value;
  }
  public resetSecretName() {
    this._secretName = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get secretNameInput() {
    return this._secretName;
  }

  // service - computed: false, optional: true, required: false
  private _service?: string; 
  public get service() {
    return this.getStringAttribute('service');
  }
  public set service(value: string) {
    this._service = value;
  }
  public resetService() {
    this._service = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get serviceInput() {
    return this._service;
  }

  // service_id - computed: false, optional: true, required: false
  private _serviceId?: string; 
  public get serviceId() {
    return this.getStringAttribute('service_id');
  }
  public set serviceId(value: string) {
    this._serviceId = value;
  }
  public resetServiceId() {
    this._serviceId = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get serviceIdInput() {
    return this._serviceId;
  }

  // simple - computed: false, optional: true, required: false
  private _simple = new WorkerVersionBindingsSimpleOutputReference(this, "simple");
  public get simple() {
    return this._simple;
  }
  public putSimple(value: WorkerVersionBindingsSimple) {
    this._simple.internalValue = value;
  }
  public resetSimple() {
    this._simple.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get simpleInput() {
    return this._simple.internalValue;
  }

  // store_id - computed: false, optional: true, required: false
  private _storeId?: string; 
  public get storeId() {
    return this.getStringAttribute('store_id');
  }
  public set storeId(value: string) {
    this._storeId = value;
  }
  public resetStoreId() {
    this._storeId = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get storeIdInput() {
    return this._storeId;
  }

  // stream - computed: false, optional: true, required: false
  private _stream?: string; 
  public get stream() {
    return this.getStringAttribute('stream');
  }
  public set stream(value: string) {
    this._stream = value;
  }
  public resetStream() {
    this._stream = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get streamInput() {
    return this._stream;
  }

  // text - computed: false, optional: true, required: false
  private _text?: string; 
  public get text() {
    return this.getStringAttribute('text');
  }
  public set text(value: string) {
    this._text = value;
  }
  public resetText() {
    this._text = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get textInput() {
    return this._text;
  }

  // tunnel_id - computed: false, optional: true, required: false
  private _tunnelId?: string; 
  public get tunnelId() {
    return this.getStringAttribute('tunnel_id');
  }
  public set tunnelId(value: string) {
    this._tunnelId = value;
  }
  public resetTunnelId() {
    this._tunnelId = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get tunnelIdInput() {
    return this._tunnelId;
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

  // usages - computed: false, optional: true, required: false
  private _usages?: string[]; 
  public get usages() {
    return cdktf.Fn.tolist(this.getListAttribute('usages'));
  }
  public set usages(value: string[]) {
    this._usages = value;
  }
  public resetUsages() {
    this._usages = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get usagesInput() {
    return this._usages;
  }

  // version_id - computed: false, optional: true, required: false
  private _versionId?: string; 
  public get versionId() {
    return this.getStringAttribute('version_id');
  }
  public set versionId(value: string) {
    this._versionId = value;
  }
  public resetVersionId() {
    this._versionId = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get versionIdInput() {
    return this._versionId;
  }

  // workflow_name - computed: false, optional: true, required: false
  private _workflowName?: string; 
  public get workflowName() {
    return this.getStringAttribute('workflow_name');
  }
  public set workflowName(value: string) {
    this._workflowName = value;
  }
  public resetWorkflowName() {
    this._workflowName = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get workflowNameInput() {
    return this._workflowName;
  }
}

export class WorkerVersionBindingsList extends cdktf.ComplexList {
  public internalValue? : WorkerVersionBindings[] | cdktf.IResolvable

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
  public get(index: number): WorkerVersionBindingsOutputReference {
    return new WorkerVersionBindingsOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface WorkerVersionCacheOptions {
  /**
  * Whether cached responses are shared across Worker version
  * uploads. This is independent of `enabled`. It can stay true
  * while caching is off, so the preference survives turning
  * caching off and back on.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#cross_version_cache WorkerVersion#cross_version_cache}
  */
  readonly crossVersionCache?: boolean | cdktf.IResolvable;
  /**
  * Whether caching is enabled for this Worker.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#enabled WorkerVersion#enabled}
  */
  readonly enabled?: boolean | cdktf.IResolvable;
}

export function workerVersionCacheOptionsToTerraform(struct?: WorkerVersionCacheOptions | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    cross_version_cache: cdktf.booleanToTerraform(struct!.crossVersionCache),
    enabled: cdktf.booleanToTerraform(struct!.enabled),
  }
}


export function workerVersionCacheOptionsToHclTerraform(struct?: WorkerVersionCacheOptions | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    cross_version_cache: {
      value: cdktf.booleanToHclTerraform(struct!.crossVersionCache),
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
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class WorkerVersionCacheOptionsOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): WorkerVersionCacheOptions | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._crossVersionCache !== undefined) {
      hasAnyValues = true;
      internalValueResult.crossVersionCache = this._crossVersionCache;
    }
    if (this._enabled !== undefined) {
      hasAnyValues = true;
      internalValueResult.enabled = this._enabled;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionCacheOptions | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._crossVersionCache = undefined;
      this._enabled = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._crossVersionCache = value.crossVersionCache;
      this._enabled = value.enabled;
    }
  }

  // cross_version_cache - computed: true, optional: true, required: false
  private _crossVersionCache?: boolean | cdktf.IResolvable; 
  public get crossVersionCache() {
    return this.getBooleanAttribute('cross_version_cache');
  }
  public set crossVersionCache(value: boolean | cdktf.IResolvable) {
    this._crossVersionCache = value;
  }
  public resetCrossVersionCache() {
    this._crossVersionCache = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get crossVersionCacheInput() {
    return this._crossVersionCache;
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
}
export interface WorkerVersionContainers {
  /**
  * Select which Durable Object class should get this container attached.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#class_name WorkerVersion#class_name}
  */
  readonly className: string;
}

export function workerVersionContainersToTerraform(struct?: WorkerVersionContainers | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    class_name: cdktf.stringToTerraform(struct!.className),
  }
}


export function workerVersionContainersToHclTerraform(struct?: WorkerVersionContainers | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    class_name: {
      value: cdktf.stringToHclTerraform(struct!.className),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class WorkerVersionContainersOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): WorkerVersionContainers | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._className !== undefined) {
      hasAnyValues = true;
      internalValueResult.className = this._className;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionContainers | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._className = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._className = value.className;
    }
  }

  // class_name - computed: false, optional: false, required: true
  private _className?: string; 
  public get className() {
    return this.getStringAttribute('class_name');
  }
  public set className(value: string) {
    this._className = value;
  }
  // Temporarily expose input value. Use with caution.
  public get classNameInput() {
    return this._className;
  }
}

export class WorkerVersionContainersList extends cdktf.ComplexList {
  public internalValue? : WorkerVersionContainers[] | cdktf.IResolvable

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
  public get(index: number): WorkerVersionContainersOutputReference {
    return new WorkerVersionContainersOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface WorkerVersionExportsCache {
  /**
  * Whether caching is enabled for this entrypoint.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#enabled WorkerVersion#enabled}
  */
  readonly enabled: boolean | cdktf.IResolvable;
}

export function workerVersionExportsCacheToTerraform(struct?: WorkerVersionExportsCache | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    enabled: cdktf.booleanToTerraform(struct!.enabled),
  }
}


export function workerVersionExportsCacheToHclTerraform(struct?: WorkerVersionExportsCache | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    enabled: {
      value: cdktf.booleanToHclTerraform(struct!.enabled),
      isBlock: false,
      type: "simple",
      storageClassType: "boolean",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class WorkerVersionExportsCacheOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): WorkerVersionExportsCache | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._enabled !== undefined) {
      hasAnyValues = true;
      internalValueResult.enabled = this._enabled;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionExportsCache | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._enabled = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._enabled = value.enabled;
    }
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
}
export interface WorkerVersionExports {
  /**
  * For `type: worker`: Cache override for this entrypoint. Overrides the Worker's
  * global `cache_options.enabled` for this entrypoint only.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#cache WorkerVersion#cache}
  */
  readonly cache?: WorkerVersionExportsCache;
  /**
  * For `type: durable-object` and `state: created`: Name of the container (declared in the upload's
  * `metadata.containers`) that backs this Durable Object. When
  * set, the namespace is container-enabled. Valid only on live
  * entries.
  * 
  * For `state: expecting-transfer`: Name of the container (declared in the upload's
  * `metadata.containers`) that backs this Durable Object once the
  * transfer settles. Valid only on live entries.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#container WorkerVersion#container}
  */
  readonly container?: string;
  /**
  * For `state: renamed`: The destination class name. Must differ from the source class
  * (the map key) and must be declared as a live (`created`) entry
  * in the same `exports` map. Write-only: never present in GET
  * responses.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#renamed_to WorkerVersion#renamed_to}
  */
  readonly renamedTo?: string;
  /**
  * For `state: created`: Live export. May be omitted; defaults to `created`.
  * 
  * For `state: deleted`: Tombstone that deletes the namespace.
  * 
  * For `state: renamed`: Tombstone that renames the namespace's class.
  * 
  * For `state: transferred`: Tombstone that transfers the namespace to another script.
  * 
  * For `state: expecting-transfer`: Target side of a two-phase transfer.
  * Available values: "created", "deleted", "renamed", "transferred", "expecting-transfer".
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#state WorkerVersion#state}
  */
  readonly state?: string;
  /**
  * For `type: durable-object` and `state: created`: Durable Object storage backend. `sqlite` is the recommended (and
  * only) backend for new namespaces. `legacy-kv` is accepted only for
  * a class whose namespace already exists as KV-backed; the `exports`
  * flow never provisions a new `legacy-kv` namespace.
  * 
  * For `type: durable-object` and `state: expecting-transfer`: Durable Object storage backend. `sqlite` is the recommended (and
  * only) backend for new namespaces. `legacy-kv` is accepted only for
  * a class whose namespace already exists as KV-backed; the `exports`
  * flow never provisions a new `legacy-kv` namespace.
  * Available values: "sqlite", "legacy-kv".
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#storage WorkerVersion#storage}
  */
  readonly storage?: string;
  /**
  * For `state: expecting-transfer`: The source script name to receive the namespace from. Must be
  * in the same account and dispatch-namespace context. Present on
  * reads for `expecting-transfer` entries.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#transfer_from WorkerVersion#transfer_from}
  */
  readonly transferFrom?: string;
  /**
  * For `state: transferred`: The destination script name. Must be in the same account and
  * the same dispatch-namespace context (or both non-dispatch).
  * Cross-dispatch-namespace transfers are rejected. Write-only:
  * never present in GET responses.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#transferred_to WorkerVersion#transferred_to}
  */
  readonly transferredTo?: string;
  /**
  * For `type: worker`: Marks this entry as a Worker entrypoint export.
  * 
  * For `type: durable-object`: Marks this entry as a Durable Object export.
  * Available values: "worker", "durable-object".
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#type WorkerVersion#type}
  */
  readonly type: string;
}

export function workerVersionExportsToTerraform(struct?: WorkerVersionExports | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    cache: workerVersionExportsCacheToTerraform(struct!.cache),
    container: cdktf.stringToTerraform(struct!.container),
    renamed_to: cdktf.stringToTerraform(struct!.renamedTo),
    state: cdktf.stringToTerraform(struct!.state),
    storage: cdktf.stringToTerraform(struct!.storage),
    transfer_from: cdktf.stringToTerraform(struct!.transferFrom),
    transferred_to: cdktf.stringToTerraform(struct!.transferredTo),
    type: cdktf.stringToTerraform(struct!.type),
  }
}


export function workerVersionExportsToHclTerraform(struct?: WorkerVersionExports | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    cache: {
      value: workerVersionExportsCacheToHclTerraform(struct!.cache),
      isBlock: true,
      type: "struct",
      storageClassType: "WorkerVersionExportsCache",
    },
    container: {
      value: cdktf.stringToHclTerraform(struct!.container),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    renamed_to: {
      value: cdktf.stringToHclTerraform(struct!.renamedTo),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    state: {
      value: cdktf.stringToHclTerraform(struct!.state),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    storage: {
      value: cdktf.stringToHclTerraform(struct!.storage),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    transfer_from: {
      value: cdktf.stringToHclTerraform(struct!.transferFrom),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    transferred_to: {
      value: cdktf.stringToHclTerraform(struct!.transferredTo),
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

export class WorkerVersionExportsOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  * @param complexObjectKey the key of this item in the map
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string, complexObjectKey: string) {
    super(terraformResource, terraformAttribute, false, complexObjectKey);
  }

  public get internalValue(): WorkerVersionExports | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._cache?.internalValue !== undefined) {
      hasAnyValues = true;
      internalValueResult.cache = this._cache?.internalValue;
    }
    if (this._container !== undefined) {
      hasAnyValues = true;
      internalValueResult.container = this._container;
    }
    if (this._renamedTo !== undefined) {
      hasAnyValues = true;
      internalValueResult.renamedTo = this._renamedTo;
    }
    if (this._state !== undefined) {
      hasAnyValues = true;
      internalValueResult.state = this._state;
    }
    if (this._storage !== undefined) {
      hasAnyValues = true;
      internalValueResult.storage = this._storage;
    }
    if (this._transferFrom !== undefined) {
      hasAnyValues = true;
      internalValueResult.transferFrom = this._transferFrom;
    }
    if (this._transferredTo !== undefined) {
      hasAnyValues = true;
      internalValueResult.transferredTo = this._transferredTo;
    }
    if (this._type !== undefined) {
      hasAnyValues = true;
      internalValueResult.type = this._type;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionExports | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._cache.internalValue = undefined;
      this._container = undefined;
      this._renamedTo = undefined;
      this._state = undefined;
      this._storage = undefined;
      this._transferFrom = undefined;
      this._transferredTo = undefined;
      this._type = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._cache.internalValue = value.cache;
      this._container = value.container;
      this._renamedTo = value.renamedTo;
      this._state = value.state;
      this._storage = value.storage;
      this._transferFrom = value.transferFrom;
      this._transferredTo = value.transferredTo;
      this._type = value.type;
    }
  }

  // cache - computed: false, optional: true, required: false
  private _cache = new WorkerVersionExportsCacheOutputReference(this, "cache");
  public get cache() {
    return this._cache;
  }
  public putCache(value: WorkerVersionExportsCache) {
    this._cache.internalValue = value;
  }
  public resetCache() {
    this._cache.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get cacheInput() {
    return this._cache.internalValue;
  }

  // container - computed: false, optional: true, required: false
  private _container?: string; 
  public get container() {
    return this.getStringAttribute('container');
  }
  public set container(value: string) {
    this._container = value;
  }
  public resetContainer() {
    this._container = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get containerInput() {
    return this._container;
  }

  // renamed_to - computed: false, optional: true, required: false
  private _renamedTo?: string; 
  public get renamedTo() {
    return this.getStringAttribute('renamed_to');
  }
  public set renamedTo(value: string) {
    this._renamedTo = value;
  }
  public resetRenamedTo() {
    this._renamedTo = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get renamedToInput() {
    return this._renamedTo;
  }

  // state - computed: false, optional: true, required: false
  private _state?: string; 
  public get state() {
    return this.getStringAttribute('state');
  }
  public set state(value: string) {
    this._state = value;
  }
  public resetState() {
    this._state = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get stateInput() {
    return this._state;
  }

  // storage - computed: false, optional: true, required: false
  private _storage?: string; 
  public get storage() {
    return this.getStringAttribute('storage');
  }
  public set storage(value: string) {
    this._storage = value;
  }
  public resetStorage() {
    this._storage = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get storageInput() {
    return this._storage;
  }

  // transfer_from - computed: false, optional: true, required: false
  private _transferFrom?: string; 
  public get transferFrom() {
    return this.getStringAttribute('transfer_from');
  }
  public set transferFrom(value: string) {
    this._transferFrom = value;
  }
  public resetTransferFrom() {
    this._transferFrom = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get transferFromInput() {
    return this._transferFrom;
  }

  // transferred_to - computed: false, optional: true, required: false
  private _transferredTo?: string; 
  public get transferredTo() {
    return this.getStringAttribute('transferred_to');
  }
  public set transferredTo(value: string) {
    this._transferredTo = value;
  }
  public resetTransferredTo() {
    this._transferredTo = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get transferredToInput() {
    return this._transferredTo;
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

export class WorkerVersionExportsMap extends cdktf.ComplexMap {
  public internalValue? : { [key: string]: WorkerVersionExports } | cdktf.IResolvable

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  constructor(protected terraformResource: cdktf.IInterpolatingParent, protected terraformAttribute: string) {
    super(terraformResource, terraformAttribute)
  }

  /**
  * @param key the key of the item to return
  */
  public get(key: string): WorkerVersionExportsOutputReference {
    return new WorkerVersionExportsOutputReference(this.terraformResource, this.terraformAttribute, key);
  }
}
export interface WorkerVersionExportsReconciliationInfo {
}

export function workerVersionExportsReconciliationInfoToTerraform(struct?: WorkerVersionExportsReconciliationInfo): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
  }
}


export function workerVersionExportsReconciliationInfoToHclTerraform(struct?: WorkerVersionExportsReconciliationInfo): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
  };
  return attrs;
}

export class WorkerVersionExportsReconciliationInfoOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): WorkerVersionExportsReconciliationInfo | undefined {
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionExportsReconciliationInfo | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
    }
  }

  // class - computed: true, optional: false, required: false
  public get class() {
    return this.getStringAttribute('class');
  }

  // message - computed: true, optional: false, required: false
  public get message() {
    return this.getStringAttribute('message');
  }

  // namespace_id - computed: true, optional: false, required: false
  public get namespaceId() {
    return this.getStringAttribute('namespace_id');
  }

  // referencing_scripts - computed: true, optional: false, required: false
  public get referencingScripts() {
    return this.getListAttribute('referencing_scripts');
  }

  // scenario - computed: true, optional: false, required: false
  public get scenario() {
    return this.getStringAttribute('scenario');
  }
}

export class WorkerVersionExportsReconciliationInfoList extends cdktf.ComplexList {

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
  public get(index: number): WorkerVersionExportsReconciliationInfoOutputReference {
    return new WorkerVersionExportsReconciliationInfoOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface WorkerVersionExportsReconciliationRenamed {
}

export function workerVersionExportsReconciliationRenamedToTerraform(struct?: WorkerVersionExportsReconciliationRenamed): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
  }
}


export function workerVersionExportsReconciliationRenamedToHclTerraform(struct?: WorkerVersionExportsReconciliationRenamed): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
  };
  return attrs;
}

export class WorkerVersionExportsReconciliationRenamedOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): WorkerVersionExportsReconciliationRenamed | undefined {
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionExportsReconciliationRenamed | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
    }
  }

  // from - computed: true, optional: false, required: false
  public get from() {
    return this.getStringAttribute('from');
  }

  // to - computed: true, optional: false, required: false
  public get to() {
    return this.getStringAttribute('to');
  }
}

export class WorkerVersionExportsReconciliationRenamedList extends cdktf.ComplexList {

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
  public get(index: number): WorkerVersionExportsReconciliationRenamedOutputReference {
    return new WorkerVersionExportsReconciliationRenamedOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface WorkerVersionExportsReconciliationTransferPending {
}

export function workerVersionExportsReconciliationTransferPendingToTerraform(struct?: WorkerVersionExportsReconciliationTransferPending): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
  }
}


export function workerVersionExportsReconciliationTransferPendingToHclTerraform(struct?: WorkerVersionExportsReconciliationTransferPending): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
  };
  return attrs;
}

export class WorkerVersionExportsReconciliationTransferPendingOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): WorkerVersionExportsReconciliationTransferPending | undefined {
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionExportsReconciliationTransferPending | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
    }
  }

  // class - computed: true, optional: false, required: false
  public get class() {
    return this.getStringAttribute('class');
  }

  // from - computed: true, optional: false, required: false
  public get from() {
    return this.getStringAttribute('from');
  }
}

export class WorkerVersionExportsReconciliationTransferPendingList extends cdktf.ComplexList {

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
  public get(index: number): WorkerVersionExportsReconciliationTransferPendingOutputReference {
    return new WorkerVersionExportsReconciliationTransferPendingOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface WorkerVersionExportsReconciliationTransferred {
}

export function workerVersionExportsReconciliationTransferredToTerraform(struct?: WorkerVersionExportsReconciliationTransferred): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
  }
}


export function workerVersionExportsReconciliationTransferredToHclTerraform(struct?: WorkerVersionExportsReconciliationTransferred): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
  };
  return attrs;
}

export class WorkerVersionExportsReconciliationTransferredOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): WorkerVersionExportsReconciliationTransferred | undefined {
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionExportsReconciliationTransferred | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
    }
  }

  // class - computed: true, optional: false, required: false
  public get class() {
    return this.getStringAttribute('class');
  }

  // phase - computed: true, optional: false, required: false
  public get phase() {
    return this.getStringAttribute('phase');
  }

  // to - computed: true, optional: false, required: false
  public get to() {
    return this.getStringAttribute('to');
  }
}

export class WorkerVersionExportsReconciliationTransferredList extends cdktf.ComplexList {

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
  public get(index: number): WorkerVersionExportsReconciliationTransferredOutputReference {
    return new WorkerVersionExportsReconciliationTransferredOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface WorkerVersionExportsReconciliationWarnings {
}

export function workerVersionExportsReconciliationWarningsToTerraform(struct?: WorkerVersionExportsReconciliationWarnings): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
  }
}


export function workerVersionExportsReconciliationWarningsToHclTerraform(struct?: WorkerVersionExportsReconciliationWarnings): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
  };
  return attrs;
}

export class WorkerVersionExportsReconciliationWarningsOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): WorkerVersionExportsReconciliationWarnings | undefined {
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionExportsReconciliationWarnings | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
    }
  }

  // class - computed: true, optional: false, required: false
  public get class() {
    return this.getStringAttribute('class');
  }

  // message - computed: true, optional: false, required: false
  public get message() {
    return this.getStringAttribute('message');
  }

  // namespace_id - computed: true, optional: false, required: false
  public get namespaceId() {
    return this.getStringAttribute('namespace_id');
  }

  // scenario - computed: true, optional: false, required: false
  public get scenario() {
    return this.getStringAttribute('scenario');
  }
}

export class WorkerVersionExportsReconciliationWarningsList extends cdktf.ComplexList {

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
  public get(index: number): WorkerVersionExportsReconciliationWarningsOutputReference {
    return new WorkerVersionExportsReconciliationWarningsOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface WorkerVersionExportsReconciliation {
}

export function workerVersionExportsReconciliationToTerraform(struct?: WorkerVersionExportsReconciliation): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
  }
}


export function workerVersionExportsReconciliationToHclTerraform(struct?: WorkerVersionExportsReconciliation): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
  };
  return attrs;
}

export class WorkerVersionExportsReconciliationOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): WorkerVersionExportsReconciliation | undefined {
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionExportsReconciliation | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
    }
  }

  // created - computed: true, optional: false, required: false
  public get created() {
    return this.getListAttribute('created');
  }

  // deleted - computed: true, optional: false, required: false
  public get deleted() {
    return this.getListAttribute('deleted');
  }

  // info - computed: true, optional: false, required: false
  private _info = new WorkerVersionExportsReconciliationInfoList(this, "info", false);
  public get info() {
    return this._info;
  }

  // removable_entries - computed: true, optional: false, required: false
  public get removableEntries() {
    return this.getListAttribute('removable_entries');
  }

  // renamed - computed: true, optional: false, required: false
  private _renamed = new WorkerVersionExportsReconciliationRenamedList(this, "renamed", false);
  public get renamed() {
    return this._renamed;
  }

  // transfer_pending - computed: true, optional: false, required: false
  private _transferPending = new WorkerVersionExportsReconciliationTransferPendingList(this, "transfer_pending", false);
  public get transferPending() {
    return this._transferPending;
  }

  // transferred - computed: true, optional: false, required: false
  private _transferred = new WorkerVersionExportsReconciliationTransferredList(this, "transferred", false);
  public get transferred() {
    return this._transferred;
  }

  // updated - computed: true, optional: false, required: false
  public get updated() {
    return this.getListAttribute('updated');
  }

  // warnings - computed: true, optional: false, required: false
  private _warnings = new WorkerVersionExportsReconciliationWarningsList(this, "warnings", false);
  public get warnings() {
    return this._warnings;
  }
}
export interface WorkerVersionLimits {
  /**
  * CPU time limit in milliseconds.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#cpu_ms WorkerVersion#cpu_ms}
  */
  readonly cpuMs?: number;
  /**
  * Subrequest limit per request.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#subrequests WorkerVersion#subrequests}
  */
  readonly subrequests?: number;
}

export function workerVersionLimitsToTerraform(struct?: WorkerVersionLimits | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    cpu_ms: cdktf.numberToTerraform(struct!.cpuMs),
    subrequests: cdktf.numberToTerraform(struct!.subrequests),
  }
}


export function workerVersionLimitsToHclTerraform(struct?: WorkerVersionLimits | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    cpu_ms: {
      value: cdktf.numberToHclTerraform(struct!.cpuMs),
      isBlock: false,
      type: "simple",
      storageClassType: "number",
    },
    subrequests: {
      value: cdktf.numberToHclTerraform(struct!.subrequests),
      isBlock: false,
      type: "simple",
      storageClassType: "number",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class WorkerVersionLimitsOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): WorkerVersionLimits | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._cpuMs !== undefined) {
      hasAnyValues = true;
      internalValueResult.cpuMs = this._cpuMs;
    }
    if (this._subrequests !== undefined) {
      hasAnyValues = true;
      internalValueResult.subrequests = this._subrequests;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionLimits | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._cpuMs = undefined;
      this._subrequests = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._cpuMs = value.cpuMs;
      this._subrequests = value.subrequests;
    }
  }

  // cpu_ms - computed: true, optional: true, required: false
  private _cpuMs?: number; 
  public get cpuMs() {
    return this.getNumberAttribute('cpu_ms');
  }
  public set cpuMs(value: number) {
    this._cpuMs = value;
  }
  public resetCpuMs() {
    this._cpuMs = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get cpuMsInput() {
    return this._cpuMs;
  }

  // subrequests - computed: true, optional: true, required: false
  private _subrequests?: number; 
  public get subrequests() {
    return this.getNumberAttribute('subrequests');
  }
  public set subrequests(value: number) {
    this._subrequests = value;
  }
  public resetSubrequests() {
    this._subrequests = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get subrequestsInput() {
    return this._subrequests;
  }
}
export interface WorkerVersionMigrationsRenamedClasses {
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#from WorkerVersion#from}
  */
  readonly from?: string;
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#to WorkerVersion#to}
  */
  readonly to?: string;
}

export function workerVersionMigrationsRenamedClassesToTerraform(struct?: WorkerVersionMigrationsRenamedClasses | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    from: cdktf.stringToTerraform(struct!.from),
    to: cdktf.stringToTerraform(struct!.to),
  }
}


export function workerVersionMigrationsRenamedClassesToHclTerraform(struct?: WorkerVersionMigrationsRenamedClasses | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    from: {
      value: cdktf.stringToHclTerraform(struct!.from),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    to: {
      value: cdktf.stringToHclTerraform(struct!.to),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class WorkerVersionMigrationsRenamedClassesOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): WorkerVersionMigrationsRenamedClasses | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._from !== undefined) {
      hasAnyValues = true;
      internalValueResult.from = this._from;
    }
    if (this._to !== undefined) {
      hasAnyValues = true;
      internalValueResult.to = this._to;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionMigrationsRenamedClasses | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._from = undefined;
      this._to = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._from = value.from;
      this._to = value.to;
    }
  }

  // from - computed: false, optional: true, required: false
  private _from?: string; 
  public get from() {
    return this.getStringAttribute('from');
  }
  public set from(value: string) {
    this._from = value;
  }
  public resetFrom() {
    this._from = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get fromInput() {
    return this._from;
  }

  // to - computed: false, optional: true, required: false
  private _to?: string; 
  public get to() {
    return this.getStringAttribute('to');
  }
  public set to(value: string) {
    this._to = value;
  }
  public resetTo() {
    this._to = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get toInput() {
    return this._to;
  }
}

export class WorkerVersionMigrationsRenamedClassesList extends cdktf.ComplexList {
  public internalValue? : WorkerVersionMigrationsRenamedClasses[] | cdktf.IResolvable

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
  public get(index: number): WorkerVersionMigrationsRenamedClassesOutputReference {
    return new WorkerVersionMigrationsRenamedClassesOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface WorkerVersionMigrationsStepsRenamedClasses {
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#from WorkerVersion#from}
  */
  readonly from?: string;
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#to WorkerVersion#to}
  */
  readonly to?: string;
}

export function workerVersionMigrationsStepsRenamedClassesToTerraform(struct?: WorkerVersionMigrationsStepsRenamedClasses | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    from: cdktf.stringToTerraform(struct!.from),
    to: cdktf.stringToTerraform(struct!.to),
  }
}


export function workerVersionMigrationsStepsRenamedClassesToHclTerraform(struct?: WorkerVersionMigrationsStepsRenamedClasses | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    from: {
      value: cdktf.stringToHclTerraform(struct!.from),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    to: {
      value: cdktf.stringToHclTerraform(struct!.to),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class WorkerVersionMigrationsStepsRenamedClassesOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): WorkerVersionMigrationsStepsRenamedClasses | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._from !== undefined) {
      hasAnyValues = true;
      internalValueResult.from = this._from;
    }
    if (this._to !== undefined) {
      hasAnyValues = true;
      internalValueResult.to = this._to;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionMigrationsStepsRenamedClasses | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._from = undefined;
      this._to = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._from = value.from;
      this._to = value.to;
    }
  }

  // from - computed: false, optional: true, required: false
  private _from?: string; 
  public get from() {
    return this.getStringAttribute('from');
  }
  public set from(value: string) {
    this._from = value;
  }
  public resetFrom() {
    this._from = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get fromInput() {
    return this._from;
  }

  // to - computed: false, optional: true, required: false
  private _to?: string; 
  public get to() {
    return this.getStringAttribute('to');
  }
  public set to(value: string) {
    this._to = value;
  }
  public resetTo() {
    this._to = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get toInput() {
    return this._to;
  }
}

export class WorkerVersionMigrationsStepsRenamedClassesList extends cdktf.ComplexList {
  public internalValue? : WorkerVersionMigrationsStepsRenamedClasses[] | cdktf.IResolvable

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
  public get(index: number): WorkerVersionMigrationsStepsRenamedClassesOutputReference {
    return new WorkerVersionMigrationsStepsRenamedClassesOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface WorkerVersionMigrationsStepsTransferredClasses {
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#from WorkerVersion#from}
  */
  readonly from?: string;
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#from_script WorkerVersion#from_script}
  */
  readonly fromScript?: string;
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#to WorkerVersion#to}
  */
  readonly to?: string;
}

export function workerVersionMigrationsStepsTransferredClassesToTerraform(struct?: WorkerVersionMigrationsStepsTransferredClasses | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    from: cdktf.stringToTerraform(struct!.from),
    from_script: cdktf.stringToTerraform(struct!.fromScript),
    to: cdktf.stringToTerraform(struct!.to),
  }
}


export function workerVersionMigrationsStepsTransferredClassesToHclTerraform(struct?: WorkerVersionMigrationsStepsTransferredClasses | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    from: {
      value: cdktf.stringToHclTerraform(struct!.from),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    from_script: {
      value: cdktf.stringToHclTerraform(struct!.fromScript),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    to: {
      value: cdktf.stringToHclTerraform(struct!.to),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class WorkerVersionMigrationsStepsTransferredClassesOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): WorkerVersionMigrationsStepsTransferredClasses | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._from !== undefined) {
      hasAnyValues = true;
      internalValueResult.from = this._from;
    }
    if (this._fromScript !== undefined) {
      hasAnyValues = true;
      internalValueResult.fromScript = this._fromScript;
    }
    if (this._to !== undefined) {
      hasAnyValues = true;
      internalValueResult.to = this._to;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionMigrationsStepsTransferredClasses | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._from = undefined;
      this._fromScript = undefined;
      this._to = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._from = value.from;
      this._fromScript = value.fromScript;
      this._to = value.to;
    }
  }

  // from - computed: false, optional: true, required: false
  private _from?: string; 
  public get from() {
    return this.getStringAttribute('from');
  }
  public set from(value: string) {
    this._from = value;
  }
  public resetFrom() {
    this._from = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get fromInput() {
    return this._from;
  }

  // from_script - computed: false, optional: true, required: false
  private _fromScript?: string; 
  public get fromScript() {
    return this.getStringAttribute('from_script');
  }
  public set fromScript(value: string) {
    this._fromScript = value;
  }
  public resetFromScript() {
    this._fromScript = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get fromScriptInput() {
    return this._fromScript;
  }

  // to - computed: false, optional: true, required: false
  private _to?: string; 
  public get to() {
    return this.getStringAttribute('to');
  }
  public set to(value: string) {
    this._to = value;
  }
  public resetTo() {
    this._to = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get toInput() {
    return this._to;
  }
}

export class WorkerVersionMigrationsStepsTransferredClassesList extends cdktf.ComplexList {
  public internalValue? : WorkerVersionMigrationsStepsTransferredClasses[] | cdktf.IResolvable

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
  public get(index: number): WorkerVersionMigrationsStepsTransferredClassesOutputReference {
    return new WorkerVersionMigrationsStepsTransferredClassesOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface WorkerVersionMigrationsSteps {
  /**
  * A list of classes to delete Durable Object namespaces from.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#deleted_classes WorkerVersion#deleted_classes}
  */
  readonly deletedClasses?: string[];
  /**
  * A list of classes to create Durable Object namespaces from.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#new_classes WorkerVersion#new_classes}
  */
  readonly newClasses?: string[];
  /**
  * A list of classes to create Durable Object namespaces with SQLite from.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#new_sqlite_classes WorkerVersion#new_sqlite_classes}
  */
  readonly newSqliteClasses?: string[];
  /**
  * A list of classes with Durable Object namespaces that were renamed.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#renamed_classes WorkerVersion#renamed_classes}
  */
  readonly renamedClasses?: WorkerVersionMigrationsStepsRenamedClasses[] | cdktf.IResolvable;
  /**
  * A list of transfers for Durable Object namespaces from a different Worker and class to a class defined in this Worker.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#transferred_classes WorkerVersion#transferred_classes}
  */
  readonly transferredClasses?: WorkerVersionMigrationsStepsTransferredClasses[] | cdktf.IResolvable;
}

export function workerVersionMigrationsStepsToTerraform(struct?: WorkerVersionMigrationsSteps | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    deleted_classes: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.deletedClasses),
    new_classes: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.newClasses),
    new_sqlite_classes: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.newSqliteClasses),
    renamed_classes: cdktf.listMapper(workerVersionMigrationsStepsRenamedClassesToTerraform, false)(struct!.renamedClasses),
    transferred_classes: cdktf.listMapper(workerVersionMigrationsStepsTransferredClassesToTerraform, false)(struct!.transferredClasses),
  }
}


export function workerVersionMigrationsStepsToHclTerraform(struct?: WorkerVersionMigrationsSteps | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    deleted_classes: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.deletedClasses),
      isBlock: false,
      type: "list",
      storageClassType: "stringList",
    },
    new_classes: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.newClasses),
      isBlock: false,
      type: "list",
      storageClassType: "stringList",
    },
    new_sqlite_classes: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.newSqliteClasses),
      isBlock: false,
      type: "list",
      storageClassType: "stringList",
    },
    renamed_classes: {
      value: cdktf.listMapperHcl(workerVersionMigrationsStepsRenamedClassesToHclTerraform, false)(struct!.renamedClasses),
      isBlock: true,
      type: "list",
      storageClassType: "WorkerVersionMigrationsStepsRenamedClassesList",
    },
    transferred_classes: {
      value: cdktf.listMapperHcl(workerVersionMigrationsStepsTransferredClassesToHclTerraform, false)(struct!.transferredClasses),
      isBlock: true,
      type: "list",
      storageClassType: "WorkerVersionMigrationsStepsTransferredClassesList",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class WorkerVersionMigrationsStepsOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): WorkerVersionMigrationsSteps | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._deletedClasses !== undefined) {
      hasAnyValues = true;
      internalValueResult.deletedClasses = this._deletedClasses;
    }
    if (this._newClasses !== undefined) {
      hasAnyValues = true;
      internalValueResult.newClasses = this._newClasses;
    }
    if (this._newSqliteClasses !== undefined) {
      hasAnyValues = true;
      internalValueResult.newSqliteClasses = this._newSqliteClasses;
    }
    if (this._renamedClasses?.internalValue !== undefined) {
      hasAnyValues = true;
      internalValueResult.renamedClasses = this._renamedClasses?.internalValue;
    }
    if (this._transferredClasses?.internalValue !== undefined) {
      hasAnyValues = true;
      internalValueResult.transferredClasses = this._transferredClasses?.internalValue;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionMigrationsSteps | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._deletedClasses = undefined;
      this._newClasses = undefined;
      this._newSqliteClasses = undefined;
      this._renamedClasses.internalValue = undefined;
      this._transferredClasses.internalValue = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._deletedClasses = value.deletedClasses;
      this._newClasses = value.newClasses;
      this._newSqliteClasses = value.newSqliteClasses;
      this._renamedClasses.internalValue = value.renamedClasses;
      this._transferredClasses.internalValue = value.transferredClasses;
    }
  }

  // deleted_classes - computed: false, optional: true, required: false
  private _deletedClasses?: string[]; 
  public get deletedClasses() {
    return this.getListAttribute('deleted_classes');
  }
  public set deletedClasses(value: string[]) {
    this._deletedClasses = value;
  }
  public resetDeletedClasses() {
    this._deletedClasses = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get deletedClassesInput() {
    return this._deletedClasses;
  }

  // new_classes - computed: false, optional: true, required: false
  private _newClasses?: string[]; 
  public get newClasses() {
    return this.getListAttribute('new_classes');
  }
  public set newClasses(value: string[]) {
    this._newClasses = value;
  }
  public resetNewClasses() {
    this._newClasses = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get newClassesInput() {
    return this._newClasses;
  }

  // new_sqlite_classes - computed: false, optional: true, required: false
  private _newSqliteClasses?: string[]; 
  public get newSqliteClasses() {
    return this.getListAttribute('new_sqlite_classes');
  }
  public set newSqliteClasses(value: string[]) {
    this._newSqliteClasses = value;
  }
  public resetNewSqliteClasses() {
    this._newSqliteClasses = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get newSqliteClassesInput() {
    return this._newSqliteClasses;
  }

  // renamed_classes - computed: false, optional: true, required: false
  private _renamedClasses = new WorkerVersionMigrationsStepsRenamedClassesList(this, "renamed_classes", false);
  public get renamedClasses() {
    return this._renamedClasses;
  }
  public putRenamedClasses(value: WorkerVersionMigrationsStepsRenamedClasses[] | cdktf.IResolvable) {
    this._renamedClasses.internalValue = value;
  }
  public resetRenamedClasses() {
    this._renamedClasses.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get renamedClassesInput() {
    return this._renamedClasses.internalValue;
  }

  // transferred_classes - computed: false, optional: true, required: false
  private _transferredClasses = new WorkerVersionMigrationsStepsTransferredClassesList(this, "transferred_classes", false);
  public get transferredClasses() {
    return this._transferredClasses;
  }
  public putTransferredClasses(value: WorkerVersionMigrationsStepsTransferredClasses[] | cdktf.IResolvable) {
    this._transferredClasses.internalValue = value;
  }
  public resetTransferredClasses() {
    this._transferredClasses.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get transferredClassesInput() {
    return this._transferredClasses.internalValue;
  }
}

export class WorkerVersionMigrationsStepsList extends cdktf.ComplexList {
  public internalValue? : WorkerVersionMigrationsSteps[] | cdktf.IResolvable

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
  public get(index: number): WorkerVersionMigrationsStepsOutputReference {
    return new WorkerVersionMigrationsStepsOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface WorkerVersionMigrationsTransferredClasses {
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#from WorkerVersion#from}
  */
  readonly from?: string;
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#from_script WorkerVersion#from_script}
  */
  readonly fromScript?: string;
  /**
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#to WorkerVersion#to}
  */
  readonly to?: string;
}

export function workerVersionMigrationsTransferredClassesToTerraform(struct?: WorkerVersionMigrationsTransferredClasses | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    from: cdktf.stringToTerraform(struct!.from),
    from_script: cdktf.stringToTerraform(struct!.fromScript),
    to: cdktf.stringToTerraform(struct!.to),
  }
}


export function workerVersionMigrationsTransferredClassesToHclTerraform(struct?: WorkerVersionMigrationsTransferredClasses | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    from: {
      value: cdktf.stringToHclTerraform(struct!.from),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    from_script: {
      value: cdktf.stringToHclTerraform(struct!.fromScript),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    to: {
      value: cdktf.stringToHclTerraform(struct!.to),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class WorkerVersionMigrationsTransferredClassesOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): WorkerVersionMigrationsTransferredClasses | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._from !== undefined) {
      hasAnyValues = true;
      internalValueResult.from = this._from;
    }
    if (this._fromScript !== undefined) {
      hasAnyValues = true;
      internalValueResult.fromScript = this._fromScript;
    }
    if (this._to !== undefined) {
      hasAnyValues = true;
      internalValueResult.to = this._to;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionMigrationsTransferredClasses | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._from = undefined;
      this._fromScript = undefined;
      this._to = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._from = value.from;
      this._fromScript = value.fromScript;
      this._to = value.to;
    }
  }

  // from - computed: false, optional: true, required: false
  private _from?: string; 
  public get from() {
    return this.getStringAttribute('from');
  }
  public set from(value: string) {
    this._from = value;
  }
  public resetFrom() {
    this._from = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get fromInput() {
    return this._from;
  }

  // from_script - computed: false, optional: true, required: false
  private _fromScript?: string; 
  public get fromScript() {
    return this.getStringAttribute('from_script');
  }
  public set fromScript(value: string) {
    this._fromScript = value;
  }
  public resetFromScript() {
    this._fromScript = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get fromScriptInput() {
    return this._fromScript;
  }

  // to - computed: false, optional: true, required: false
  private _to?: string; 
  public get to() {
    return this.getStringAttribute('to');
  }
  public set to(value: string) {
    this._to = value;
  }
  public resetTo() {
    this._to = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get toInput() {
    return this._to;
  }
}

export class WorkerVersionMigrationsTransferredClassesList extends cdktf.ComplexList {
  public internalValue? : WorkerVersionMigrationsTransferredClasses[] | cdktf.IResolvable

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
  public get(index: number): WorkerVersionMigrationsTransferredClassesOutputReference {
    return new WorkerVersionMigrationsTransferredClassesOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface WorkerVersionMigrations {
  /**
  * A list of classes to delete Durable Object namespaces from.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#deleted_classes WorkerVersion#deleted_classes}
  */
  readonly deletedClasses?: string[];
  /**
  * A list of classes to create Durable Object namespaces from.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#new_classes WorkerVersion#new_classes}
  */
  readonly newClasses?: string[];
  /**
  * A list of classes to create Durable Object namespaces with SQLite from.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#new_sqlite_classes WorkerVersion#new_sqlite_classes}
  */
  readonly newSqliteClasses?: string[];
  /**
  * Tag to set as the latest migration tag.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#new_tag WorkerVersion#new_tag}
  */
  readonly newTag?: string;
  /**
  * Tag used to verify against the latest migration tag for this Worker. If they don't match, the upload is rejected.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#old_tag WorkerVersion#old_tag}
  */
  readonly oldTag?: string;
  /**
  * A list of classes with Durable Object namespaces that were renamed.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#renamed_classes WorkerVersion#renamed_classes}
  */
  readonly renamedClasses?: WorkerVersionMigrationsRenamedClasses[] | cdktf.IResolvable;
  /**
  * Migrations to apply in order.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#steps WorkerVersion#steps}
  */
  readonly steps?: WorkerVersionMigrationsSteps[] | cdktf.IResolvable;
  /**
  * A list of transfers for Durable Object namespaces from a different Worker and class to a class defined in this Worker.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#transferred_classes WorkerVersion#transferred_classes}
  */
  readonly transferredClasses?: WorkerVersionMigrationsTransferredClasses[] | cdktf.IResolvable;
}

export function workerVersionMigrationsToTerraform(struct?: WorkerVersionMigrations | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    deleted_classes: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.deletedClasses),
    new_classes: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.newClasses),
    new_sqlite_classes: cdktf.listMapper(cdktf.stringToTerraform, false)(struct!.newSqliteClasses),
    new_tag: cdktf.stringToTerraform(struct!.newTag),
    old_tag: cdktf.stringToTerraform(struct!.oldTag),
    renamed_classes: cdktf.listMapper(workerVersionMigrationsRenamedClassesToTerraform, false)(struct!.renamedClasses),
    steps: cdktf.listMapper(workerVersionMigrationsStepsToTerraform, false)(struct!.steps),
    transferred_classes: cdktf.listMapper(workerVersionMigrationsTransferredClassesToTerraform, false)(struct!.transferredClasses),
  }
}


export function workerVersionMigrationsToHclTerraform(struct?: WorkerVersionMigrations | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    deleted_classes: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.deletedClasses),
      isBlock: false,
      type: "list",
      storageClassType: "stringList",
    },
    new_classes: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.newClasses),
      isBlock: false,
      type: "list",
      storageClassType: "stringList",
    },
    new_sqlite_classes: {
      value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(struct!.newSqliteClasses),
      isBlock: false,
      type: "list",
      storageClassType: "stringList",
    },
    new_tag: {
      value: cdktf.stringToHclTerraform(struct!.newTag),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    old_tag: {
      value: cdktf.stringToHclTerraform(struct!.oldTag),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    renamed_classes: {
      value: cdktf.listMapperHcl(workerVersionMigrationsRenamedClassesToHclTerraform, false)(struct!.renamedClasses),
      isBlock: true,
      type: "list",
      storageClassType: "WorkerVersionMigrationsRenamedClassesList",
    },
    steps: {
      value: cdktf.listMapperHcl(workerVersionMigrationsStepsToHclTerraform, false)(struct!.steps),
      isBlock: true,
      type: "list",
      storageClassType: "WorkerVersionMigrationsStepsList",
    },
    transferred_classes: {
      value: cdktf.listMapperHcl(workerVersionMigrationsTransferredClassesToHclTerraform, false)(struct!.transferredClasses),
      isBlock: true,
      type: "list",
      storageClassType: "WorkerVersionMigrationsTransferredClassesList",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class WorkerVersionMigrationsOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): WorkerVersionMigrations | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._deletedClasses !== undefined) {
      hasAnyValues = true;
      internalValueResult.deletedClasses = this._deletedClasses;
    }
    if (this._newClasses !== undefined) {
      hasAnyValues = true;
      internalValueResult.newClasses = this._newClasses;
    }
    if (this._newSqliteClasses !== undefined) {
      hasAnyValues = true;
      internalValueResult.newSqliteClasses = this._newSqliteClasses;
    }
    if (this._newTag !== undefined) {
      hasAnyValues = true;
      internalValueResult.newTag = this._newTag;
    }
    if (this._oldTag !== undefined) {
      hasAnyValues = true;
      internalValueResult.oldTag = this._oldTag;
    }
    if (this._renamedClasses?.internalValue !== undefined) {
      hasAnyValues = true;
      internalValueResult.renamedClasses = this._renamedClasses?.internalValue;
    }
    if (this._steps?.internalValue !== undefined) {
      hasAnyValues = true;
      internalValueResult.steps = this._steps?.internalValue;
    }
    if (this._transferredClasses?.internalValue !== undefined) {
      hasAnyValues = true;
      internalValueResult.transferredClasses = this._transferredClasses?.internalValue;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionMigrations | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._deletedClasses = undefined;
      this._newClasses = undefined;
      this._newSqliteClasses = undefined;
      this._newTag = undefined;
      this._oldTag = undefined;
      this._renamedClasses.internalValue = undefined;
      this._steps.internalValue = undefined;
      this._transferredClasses.internalValue = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._deletedClasses = value.deletedClasses;
      this._newClasses = value.newClasses;
      this._newSqliteClasses = value.newSqliteClasses;
      this._newTag = value.newTag;
      this._oldTag = value.oldTag;
      this._renamedClasses.internalValue = value.renamedClasses;
      this._steps.internalValue = value.steps;
      this._transferredClasses.internalValue = value.transferredClasses;
    }
  }

  // deleted_classes - computed: false, optional: true, required: false
  private _deletedClasses?: string[]; 
  public get deletedClasses() {
    return this.getListAttribute('deleted_classes');
  }
  public set deletedClasses(value: string[]) {
    this._deletedClasses = value;
  }
  public resetDeletedClasses() {
    this._deletedClasses = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get deletedClassesInput() {
    return this._deletedClasses;
  }

  // new_classes - computed: false, optional: true, required: false
  private _newClasses?: string[]; 
  public get newClasses() {
    return this.getListAttribute('new_classes');
  }
  public set newClasses(value: string[]) {
    this._newClasses = value;
  }
  public resetNewClasses() {
    this._newClasses = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get newClassesInput() {
    return this._newClasses;
  }

  // new_sqlite_classes - computed: false, optional: true, required: false
  private _newSqliteClasses?: string[]; 
  public get newSqliteClasses() {
    return this.getListAttribute('new_sqlite_classes');
  }
  public set newSqliteClasses(value: string[]) {
    this._newSqliteClasses = value;
  }
  public resetNewSqliteClasses() {
    this._newSqliteClasses = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get newSqliteClassesInput() {
    return this._newSqliteClasses;
  }

  // new_tag - computed: false, optional: true, required: false
  private _newTag?: string; 
  public get newTag() {
    return this.getStringAttribute('new_tag');
  }
  public set newTag(value: string) {
    this._newTag = value;
  }
  public resetNewTag() {
    this._newTag = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get newTagInput() {
    return this._newTag;
  }

  // old_tag - computed: false, optional: true, required: false
  private _oldTag?: string; 
  public get oldTag() {
    return this.getStringAttribute('old_tag');
  }
  public set oldTag(value: string) {
    this._oldTag = value;
  }
  public resetOldTag() {
    this._oldTag = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get oldTagInput() {
    return this._oldTag;
  }

  // renamed_classes - computed: false, optional: true, required: false
  private _renamedClasses = new WorkerVersionMigrationsRenamedClassesList(this, "renamed_classes", false);
  public get renamedClasses() {
    return this._renamedClasses;
  }
  public putRenamedClasses(value: WorkerVersionMigrationsRenamedClasses[] | cdktf.IResolvable) {
    this._renamedClasses.internalValue = value;
  }
  public resetRenamedClasses() {
    this._renamedClasses.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get renamedClassesInput() {
    return this._renamedClasses.internalValue;
  }

  // steps - computed: false, optional: true, required: false
  private _steps = new WorkerVersionMigrationsStepsList(this, "steps", false);
  public get steps() {
    return this._steps;
  }
  public putSteps(value: WorkerVersionMigrationsSteps[] | cdktf.IResolvable) {
    this._steps.internalValue = value;
  }
  public resetSteps() {
    this._steps.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get stepsInput() {
    return this._steps.internalValue;
  }

  // transferred_classes - computed: false, optional: true, required: false
  private _transferredClasses = new WorkerVersionMigrationsTransferredClassesList(this, "transferred_classes", false);
  public get transferredClasses() {
    return this._transferredClasses;
  }
  public putTransferredClasses(value: WorkerVersionMigrationsTransferredClasses[] | cdktf.IResolvable) {
    this._transferredClasses.internalValue = value;
  }
  public resetTransferredClasses() {
    this._transferredClasses.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get transferredClassesInput() {
    return this._transferredClasses.internalValue;
  }
}
export interface WorkerVersionModules {
  /**
  * The base64-encoded module content.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#content_base64 WorkerVersion#content_base64}
  */
  readonly contentBase64?: string;
  /**
  * The file path of the module content.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#content_file WorkerVersion#content_file}
  */
  readonly contentFile?: string;
  /**
  * The content type of the module.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#content_type WorkerVersion#content_type}
  */
  readonly contentType: string;
  /**
  * The name of the module.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#name WorkerVersion#name}
  */
  readonly name: string;
}

export function workerVersionModulesToTerraform(struct?: WorkerVersionModules | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    content_base64: cdktf.stringToTerraform(struct!.contentBase64),
    content_file: cdktf.stringToTerraform(struct!.contentFile),
    content_type: cdktf.stringToTerraform(struct!.contentType),
    name: cdktf.stringToTerraform(struct!.name),
  }
}


export function workerVersionModulesToHclTerraform(struct?: WorkerVersionModules | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    content_base64: {
      value: cdktf.stringToHclTerraform(struct!.contentBase64),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    content_file: {
      value: cdktf.stringToHclTerraform(struct!.contentFile),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    content_type: {
      value: cdktf.stringToHclTerraform(struct!.contentType),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    name: {
      value: cdktf.stringToHclTerraform(struct!.name),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class WorkerVersionModulesOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): WorkerVersionModules | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._contentBase64 !== undefined) {
      hasAnyValues = true;
      internalValueResult.contentBase64 = this._contentBase64;
    }
    if (this._contentFile !== undefined) {
      hasAnyValues = true;
      internalValueResult.contentFile = this._contentFile;
    }
    if (this._contentType !== undefined) {
      hasAnyValues = true;
      internalValueResult.contentType = this._contentType;
    }
    if (this._name !== undefined) {
      hasAnyValues = true;
      internalValueResult.name = this._name;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionModules | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._contentBase64 = undefined;
      this._contentFile = undefined;
      this._contentType = undefined;
      this._name = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._contentBase64 = value.contentBase64;
      this._contentFile = value.contentFile;
      this._contentType = value.contentType;
      this._name = value.name;
    }
  }

  // content_base64 - computed: false, optional: true, required: false
  private _contentBase64?: string; 
  public get contentBase64() {
    return this.getStringAttribute('content_base64');
  }
  public set contentBase64(value: string) {
    this._contentBase64 = value;
  }
  public resetContentBase64() {
    this._contentBase64 = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get contentBase64Input() {
    return this._contentBase64;
  }

  // content_file - computed: false, optional: true, required: false
  private _contentFile?: string; 
  public get contentFile() {
    return this.getStringAttribute('content_file');
  }
  public set contentFile(value: string) {
    this._contentFile = value;
  }
  public resetContentFile() {
    this._contentFile = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get contentFileInput() {
    return this._contentFile;
  }

  // content_sha256 - computed: true, optional: false, required: false
  public get contentSha256() {
    return this.getStringAttribute('content_sha256');
  }

  // content_type - computed: false, optional: false, required: true
  private _contentType?: string; 
  public get contentType() {
    return this.getStringAttribute('content_type');
  }
  public set contentType(value: string) {
    this._contentType = value;
  }
  // Temporarily expose input value. Use with caution.
  public get contentTypeInput() {
    return this._contentType;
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
}

export class WorkerVersionModulesList extends cdktf.ComplexList {
  public internalValue? : WorkerVersionModules[] | cdktf.IResolvable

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
  public get(index: number): WorkerVersionModulesOutputReference {
    return new WorkerVersionModulesOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface WorkerVersionPackageDependencies {
  /**
  * The exact version that was resolved and installed by the package manager.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#installed_version WorkerVersion#installed_version}
  */
  readonly installedVersion: string;
  /**
  * The npm package name.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#name WorkerVersion#name}
  */
  readonly name: string;
  /**
  * The version constraint as written in package.json.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#package_json_version WorkerVersion#package_json_version}
  */
  readonly packageJsonVersion: string;
}

export function workerVersionPackageDependenciesToTerraform(struct?: WorkerVersionPackageDependencies | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    installed_version: cdktf.stringToTerraform(struct!.installedVersion),
    name: cdktf.stringToTerraform(struct!.name),
    package_json_version: cdktf.stringToTerraform(struct!.packageJsonVersion),
  }
}


export function workerVersionPackageDependenciesToHclTerraform(struct?: WorkerVersionPackageDependencies | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    installed_version: {
      value: cdktf.stringToHclTerraform(struct!.installedVersion),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    name: {
      value: cdktf.stringToHclTerraform(struct!.name),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    package_json_version: {
      value: cdktf.stringToHclTerraform(struct!.packageJsonVersion),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class WorkerVersionPackageDependenciesOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): WorkerVersionPackageDependencies | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._installedVersion !== undefined) {
      hasAnyValues = true;
      internalValueResult.installedVersion = this._installedVersion;
    }
    if (this._name !== undefined) {
      hasAnyValues = true;
      internalValueResult.name = this._name;
    }
    if (this._packageJsonVersion !== undefined) {
      hasAnyValues = true;
      internalValueResult.packageJsonVersion = this._packageJsonVersion;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionPackageDependencies | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._installedVersion = undefined;
      this._name = undefined;
      this._packageJsonVersion = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._installedVersion = value.installedVersion;
      this._name = value.name;
      this._packageJsonVersion = value.packageJsonVersion;
    }
  }

  // installed_version - computed: false, optional: false, required: true
  private _installedVersion?: string; 
  public get installedVersion() {
    return this.getStringAttribute('installed_version');
  }
  public set installedVersion(value: string) {
    this._installedVersion = value;
  }
  // Temporarily expose input value. Use with caution.
  public get installedVersionInput() {
    return this._installedVersion;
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

  // package_json_version - computed: false, optional: false, required: true
  private _packageJsonVersion?: string; 
  public get packageJsonVersion() {
    return this.getStringAttribute('package_json_version');
  }
  public set packageJsonVersion(value: string) {
    this._packageJsonVersion = value;
  }
  // Temporarily expose input value. Use with caution.
  public get packageJsonVersionInput() {
    return this._packageJsonVersion;
  }
}

export class WorkerVersionPackageDependenciesList extends cdktf.ComplexList {
  public internalValue? : WorkerVersionPackageDependencies[] | cdktf.IResolvable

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
  public get(index: number): WorkerVersionPackageDependenciesOutputReference {
    return new WorkerVersionPackageDependenciesOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface WorkerVersionPlacementTarget {
  /**
  * TCP host:port for targeted placement.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#host WorkerVersion#host}
  */
  readonly host?: string;
  /**
  * HTTP hostname for targeted placement.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#hostname WorkerVersion#hostname}
  */
  readonly hostname?: string;
  /**
  * Cloud region in format 'provider:region'.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#region WorkerVersion#region}
  */
  readonly region?: string;
}

export function workerVersionPlacementTargetToTerraform(struct?: WorkerVersionPlacementTarget | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    host: cdktf.stringToTerraform(struct!.host),
    hostname: cdktf.stringToTerraform(struct!.hostname),
    region: cdktf.stringToTerraform(struct!.region),
  }
}


export function workerVersionPlacementTargetToHclTerraform(struct?: WorkerVersionPlacementTarget | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    host: {
      value: cdktf.stringToHclTerraform(struct!.host),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    hostname: {
      value: cdktf.stringToHclTerraform(struct!.hostname),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    region: {
      value: cdktf.stringToHclTerraform(struct!.region),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class WorkerVersionPlacementTargetOutputReference extends cdktf.ComplexObject {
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

  public get internalValue(): WorkerVersionPlacementTarget | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._host !== undefined) {
      hasAnyValues = true;
      internalValueResult.host = this._host;
    }
    if (this._hostname !== undefined) {
      hasAnyValues = true;
      internalValueResult.hostname = this._hostname;
    }
    if (this._region !== undefined) {
      hasAnyValues = true;
      internalValueResult.region = this._region;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionPlacementTarget | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._host = undefined;
      this._hostname = undefined;
      this._region = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._host = value.host;
      this._hostname = value.hostname;
      this._region = value.region;
    }
  }

  // host - computed: false, optional: true, required: false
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

  // hostname - computed: false, optional: true, required: false
  private _hostname?: string; 
  public get hostname() {
    return this.getStringAttribute('hostname');
  }
  public set hostname(value: string) {
    this._hostname = value;
  }
  public resetHostname() {
    this._hostname = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get hostnameInput() {
    return this._hostname;
  }

  // region - computed: false, optional: true, required: false
  private _region?: string; 
  public get region() {
    return this.getStringAttribute('region');
  }
  public set region(value: string) {
    this._region = value;
  }
  public resetRegion() {
    this._region = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get regionInput() {
    return this._region;
  }
}

export class WorkerVersionPlacementTargetList extends cdktf.ComplexList {
  public internalValue? : WorkerVersionPlacementTarget[] | cdktf.IResolvable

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
  public get(index: number): WorkerVersionPlacementTargetOutputReference {
    return new WorkerVersionPlacementTargetOutputReference(this.terraformResource, this.terraformAttribute, index, this.wrapsSet);
  }
}
export interface WorkerVersionPlacement {
  /**
  * TCP host and port for targeted placement.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#host WorkerVersion#host}
  */
  readonly host?: string;
  /**
  * HTTP hostname for targeted placement.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#hostname WorkerVersion#hostname}
  */
  readonly hostname?: string;
  /**
  * Enables [Smart Placement](https://developers.cloudflare.com/workers/configuration/smart-placement).
  * 
  * Targeted placement mode.
  * Available values: "smart", "targeted".
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#mode WorkerVersion#mode}
  */
  readonly mode?: string;
  /**
  * Cloud region for targeted placement in format 'provider:region'.
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#region WorkerVersion#region}
  */
  readonly region?: string;
  /**
  * Array of placement targets (currently limited to single target).
  *
  * Docs at Terraform Registry: {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#target WorkerVersion#target}
  */
  readonly target?: WorkerVersionPlacementTarget[] | cdktf.IResolvable;
}

export function workerVersionPlacementToTerraform(struct?: WorkerVersionPlacement | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  return {
    host: cdktf.stringToTerraform(struct!.host),
    hostname: cdktf.stringToTerraform(struct!.hostname),
    mode: cdktf.stringToTerraform(struct!.mode),
    region: cdktf.stringToTerraform(struct!.region),
    target: cdktf.listMapper(workerVersionPlacementTargetToTerraform, false)(struct!.target),
  }
}


export function workerVersionPlacementToHclTerraform(struct?: WorkerVersionPlacement | cdktf.IResolvable): any {
  if (!cdktf.canInspect(struct) || cdktf.Tokenization.isResolvable(struct)) { return struct; }
  if (cdktf.isComplexElement(struct)) {
    throw new Error("A complex element was used as configuration, this is not supported: https://cdk.tf/complex-object-as-configuration");
  }
  const attrs = {
    host: {
      value: cdktf.stringToHclTerraform(struct!.host),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    hostname: {
      value: cdktf.stringToHclTerraform(struct!.hostname),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    mode: {
      value: cdktf.stringToHclTerraform(struct!.mode),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    region: {
      value: cdktf.stringToHclTerraform(struct!.region),
      isBlock: false,
      type: "simple",
      storageClassType: "string",
    },
    target: {
      value: cdktf.listMapperHcl(workerVersionPlacementTargetToHclTerraform, false)(struct!.target),
      isBlock: true,
      type: "list",
      storageClassType: "WorkerVersionPlacementTargetList",
    },
  };

  // remove undefined attributes
  return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined));
}

export class WorkerVersionPlacementOutputReference extends cdktf.ComplexObject {
  private isEmptyObject = false;
  private resolvableValue?: cdktf.IResolvable;

  /**
  * @param terraformResource The parent resource
  * @param terraformAttribute The attribute on the parent resource this class is referencing
  */
  public constructor(terraformResource: cdktf.IInterpolatingParent, terraformAttribute: string) {
    super(terraformResource, terraformAttribute, false);
  }

  public get internalValue(): WorkerVersionPlacement | cdktf.IResolvable | undefined {
    if (this.resolvableValue) {
      return this.resolvableValue;
    }
    let hasAnyValues = this.isEmptyObject;
    const internalValueResult: any = {};
    if (this._host !== undefined) {
      hasAnyValues = true;
      internalValueResult.host = this._host;
    }
    if (this._hostname !== undefined) {
      hasAnyValues = true;
      internalValueResult.hostname = this._hostname;
    }
    if (this._mode !== undefined) {
      hasAnyValues = true;
      internalValueResult.mode = this._mode;
    }
    if (this._region !== undefined) {
      hasAnyValues = true;
      internalValueResult.region = this._region;
    }
    if (this._target?.internalValue !== undefined) {
      hasAnyValues = true;
      internalValueResult.target = this._target?.internalValue;
    }
    return hasAnyValues ? internalValueResult : undefined;
  }

  public set internalValue(value: WorkerVersionPlacement | cdktf.IResolvable | undefined) {
    if (value === undefined) {
      this.isEmptyObject = false;
      this.resolvableValue = undefined;
      this._host = undefined;
      this._hostname = undefined;
      this._mode = undefined;
      this._region = undefined;
      this._target.internalValue = undefined;
    }
    else if (cdktf.Tokenization.isResolvable(value)) {
      this.isEmptyObject = false;
      this.resolvableValue = value;
    }
    else {
      this.isEmptyObject = Object.keys(value).length === 0;
      this.resolvableValue = undefined;
      this._host = value.host;
      this._hostname = value.hostname;
      this._mode = value.mode;
      this._region = value.region;
      this._target.internalValue = value.target;
    }
  }

  // host - computed: false, optional: true, required: false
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

  // hostname - computed: false, optional: true, required: false
  private _hostname?: string; 
  public get hostname() {
    return this.getStringAttribute('hostname');
  }
  public set hostname(value: string) {
    this._hostname = value;
  }
  public resetHostname() {
    this._hostname = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get hostnameInput() {
    return this._hostname;
  }

  // mode - computed: false, optional: true, required: false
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

  // region - computed: false, optional: true, required: false
  private _region?: string; 
  public get region() {
    return this.getStringAttribute('region');
  }
  public set region(value: string) {
    this._region = value;
  }
  public resetRegion() {
    this._region = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get regionInput() {
    return this._region;
  }

  // target - computed: false, optional: true, required: false
  private _target = new WorkerVersionPlacementTargetList(this, "target", false);
  public get target() {
    return this._target;
  }
  public putTarget(value: WorkerVersionPlacementTarget[] | cdktf.IResolvable) {
    this._target.internalValue = value;
  }
  public resetTarget() {
    this._target.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get targetInput() {
    return this._target.internalValue;
  }
}

/**
* Represents a {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version cloudflare_worker_version}
*/
export class WorkerVersion extends cdktf.TerraformResource {

  // =================
  // STATIC PROPERTIES
  // =================
  public static readonly tfResourceType = "cloudflare_worker_version";

  // ==============
  // STATIC Methods
  // ==============
  /**
  * Generates CDKTF code for importing a WorkerVersion resource upon running "cdktf plan <stack-name>"
  * @param scope The scope in which to define this construct
  * @param importToId The construct id used in the generated config for the WorkerVersion to import
  * @param importFromId The id of the existing WorkerVersion that should be imported. Refer to the {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version#import import section} in the documentation of this resource for the id to use
  * @param provider? Optional instance of the provider where the WorkerVersion to import is found
  */
  public static generateConfigForImport(scope: Construct, importToId: string, importFromId: string, provider?: cdktf.TerraformProvider) {
        return new cdktf.ImportableResource(scope, importToId, { terraformResourceType: "cloudflare_worker_version", importId: importFromId, provider });
      }

  // ===========
  // INITIALIZER
  // ===========

  /**
  * Create a new {@link https://registry.terraform.io/providers/cloudflare/cloudflare/5.30.0/docs/resources/worker_version cloudflare_worker_version} Resource
  *
  * @param scope The scope in which to define this construct
  * @param id The scoped construct ID. Must be unique amongst siblings in the same scope
  * @param options WorkerVersionConfig
  */
  public constructor(scope: Construct, id: string, config: WorkerVersionConfig) {
    super(scope, id, {
      terraformResourceType: 'cloudflare_worker_version',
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
    this._annotations.internalValue = config.annotations;
    this._assets.internalValue = config.assets;
    this._bindings.internalValue = config.bindings;
    this._cacheOptions.internalValue = config.cacheOptions;
    this._compatibilityDate = config.compatibilityDate;
    this._compatibilityFlags = config.compatibilityFlags;
    this._containers.internalValue = config.containers;
    this._deploy = config.deploy;
    this._exports.internalValue = config.exports;
    this._include = config.include;
    this._limits.internalValue = config.limits;
    this._mainModule = config.mainModule;
    this._migrations.internalValue = config.migrations;
    this._modules.internalValue = config.modules;
    this._packageDependencies.internalValue = config.packageDependencies;
    this._placement.internalValue = config.placement;
    this._usageModel = config.usageModel;
    this._workerId = config.workerId;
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

  // annotations - computed: true, optional: true, required: false
  private _annotations = new WorkerVersionAnnotationsOutputReference(this, "annotations");
  public get annotations() {
    return this._annotations;
  }
  public putAnnotations(value: WorkerVersionAnnotations) {
    this._annotations.internalValue = value;
  }
  public resetAnnotations() {
    this._annotations.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get annotationsInput() {
    return this._annotations.internalValue;
  }

  // assets - computed: false, optional: true, required: false
  private _assets = new WorkerVersionAssetsOutputReference(this, "assets");
  public get assets() {
    return this._assets;
  }
  public putAssets(value: WorkerVersionAssets) {
    this._assets.internalValue = value;
  }
  public resetAssets() {
    this._assets.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get assetsInput() {
    return this._assets.internalValue;
  }

  // author_email - computed: true, optional: false, required: false
  public get authorEmail() {
    return this.getStringAttribute('author_email');
  }

  // author_id - computed: true, optional: false, required: false
  public get authorId() {
    return this.getStringAttribute('author_id');
  }

  // bindings - computed: false, optional: true, required: false
  private _bindings = new WorkerVersionBindingsList(this, "bindings", false);
  public get bindings() {
    return this._bindings;
  }
  public putBindings(value: WorkerVersionBindings[] | cdktf.IResolvable) {
    this._bindings.internalValue = value;
  }
  public resetBindings() {
    this._bindings.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get bindingsInput() {
    return this._bindings.internalValue;
  }

  // cache_options - computed: true, optional: true, required: false
  private _cacheOptions = new WorkerVersionCacheOptionsOutputReference(this, "cache_options");
  public get cacheOptions() {
    return this._cacheOptions;
  }
  public putCacheOptions(value: WorkerVersionCacheOptions) {
    this._cacheOptions.internalValue = value;
  }
  public resetCacheOptions() {
    this._cacheOptions.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get cacheOptionsInput() {
    return this._cacheOptions.internalValue;
  }

  // compatibility_date - computed: false, optional: true, required: false
  private _compatibilityDate?: string; 
  public get compatibilityDate() {
    return this.getStringAttribute('compatibility_date');
  }
  public set compatibilityDate(value: string) {
    this._compatibilityDate = value;
  }
  public resetCompatibilityDate() {
    this._compatibilityDate = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get compatibilityDateInput() {
    return this._compatibilityDate;
  }

  // compatibility_flags - computed: true, optional: true, required: false
  private _compatibilityFlags?: string[]; 
  public get compatibilityFlags() {
    return cdktf.Fn.tolist(this.getListAttribute('compatibility_flags'));
  }
  public set compatibilityFlags(value: string[]) {
    this._compatibilityFlags = value;
  }
  public resetCompatibilityFlags() {
    this._compatibilityFlags = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get compatibilityFlagsInput() {
    return this._compatibilityFlags;
  }

  // containers - computed: false, optional: true, required: false
  private _containers = new WorkerVersionContainersList(this, "containers", true);
  public get containers() {
    return this._containers;
  }
  public putContainers(value: WorkerVersionContainers[] | cdktf.IResolvable) {
    this._containers.internalValue = value;
  }
  public resetContainers() {
    this._containers.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get containersInput() {
    return this._containers.internalValue;
  }

  // created_on - computed: true, optional: false, required: false
  public get createdOn() {
    return this.getStringAttribute('created_on');
  }

  // deploy - computed: false, optional: true, required: false
  private _deploy?: boolean | cdktf.IResolvable; 
  public get deploy() {
    return this.getBooleanAttribute('deploy');
  }
  public set deploy(value: boolean | cdktf.IResolvable) {
    this._deploy = value;
  }
  public resetDeploy() {
    this._deploy = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get deployInput() {
    return this._deploy;
  }

  // exports - computed: false, optional: true, required: false
  private _exports = new WorkerVersionExportsMap(this, "exports");
  public get exports() {
    return this._exports;
  }
  public putExports(value: { [key: string]: WorkerVersionExports } | cdktf.IResolvable) {
    this._exports.internalValue = value;
  }
  public resetExports() {
    this._exports.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get exportsInput() {
    return this._exports.internalValue;
  }

  // exports_reconciliation - computed: true, optional: false, required: false
  private _exportsReconciliation = new WorkerVersionExportsReconciliationOutputReference(this, "exports_reconciliation");
  public get exportsReconciliation() {
    return this._exportsReconciliation;
  }

  // id - computed: true, optional: false, required: false
  public get id() {
    return this.getStringAttribute('id');
  }

  // include - computed: false, optional: true, required: false
  private _include?: string; 
  public get include() {
    return this.getStringAttribute('include');
  }
  public set include(value: string) {
    this._include = value;
  }
  public resetInclude() {
    this._include = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get includeInput() {
    return this._include;
  }

  // limits - computed: true, optional: true, required: false
  private _limits = new WorkerVersionLimitsOutputReference(this, "limits");
  public get limits() {
    return this._limits;
  }
  public putLimits(value: WorkerVersionLimits) {
    this._limits.internalValue = value;
  }
  public resetLimits() {
    this._limits.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get limitsInput() {
    return this._limits.internalValue;
  }

  // main_module - computed: false, optional: true, required: false
  private _mainModule?: string; 
  public get mainModule() {
    return this.getStringAttribute('main_module');
  }
  public set mainModule(value: string) {
    this._mainModule = value;
  }
  public resetMainModule() {
    this._mainModule = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get mainModuleInput() {
    return this._mainModule;
  }

  // main_script_base64 - computed: true, optional: false, required: false
  public get mainScriptBase64() {
    return this.getStringAttribute('main_script_base64');
  }

  // migration_tag - computed: true, optional: false, required: false
  public get migrationTag() {
    return this.getStringAttribute('migration_tag');
  }

  // migrations - computed: false, optional: true, required: false
  private _migrations = new WorkerVersionMigrationsOutputReference(this, "migrations");
  public get migrations() {
    return this._migrations;
  }
  public putMigrations(value: WorkerVersionMigrations) {
    this._migrations.internalValue = value;
  }
  public resetMigrations() {
    this._migrations.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get migrationsInput() {
    return this._migrations.internalValue;
  }

  // modules - computed: false, optional: true, required: false
  private _modules = new WorkerVersionModulesList(this, "modules", true);
  public get modules() {
    return this._modules;
  }
  public putModules(value: WorkerVersionModules[] | cdktf.IResolvable) {
    this._modules.internalValue = value;
  }
  public resetModules() {
    this._modules.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get modulesInput() {
    return this._modules.internalValue;
  }

  // number - computed: true, optional: false, required: false
  public get number() {
    return this.getNumberAttribute('number');
  }

  // package_dependencies - computed: false, optional: true, required: false
  private _packageDependencies = new WorkerVersionPackageDependenciesList(this, "package_dependencies", false);
  public get packageDependencies() {
    return this._packageDependencies;
  }
  public putPackageDependencies(value: WorkerVersionPackageDependencies[] | cdktf.IResolvable) {
    this._packageDependencies.internalValue = value;
  }
  public resetPackageDependencies() {
    this._packageDependencies.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get packageDependenciesInput() {
    return this._packageDependencies.internalValue;
  }

  // placement - computed: false, optional: true, required: false
  private _placement = new WorkerVersionPlacementOutputReference(this, "placement");
  public get placement() {
    return this._placement;
  }
  public putPlacement(value: WorkerVersionPlacement) {
    this._placement.internalValue = value;
  }
  public resetPlacement() {
    this._placement.internalValue = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get placementInput() {
    return this._placement.internalValue;
  }

  // source - computed: true, optional: false, required: false
  public get source() {
    return this.getStringAttribute('source');
  }

  // startup_time_ms - computed: true, optional: false, required: false
  public get startupTimeMs() {
    return this.getNumberAttribute('startup_time_ms');
  }

  // urls - computed: true, optional: false, required: false
  public get urls() {
    return this.getListAttribute('urls');
  }

  // usage_model - computed: true, optional: true, required: false
  private _usageModel?: string; 
  public get usageModel() {
    return this.getStringAttribute('usage_model');
  }
  public set usageModel(value: string) {
    this._usageModel = value;
  }
  public resetUsageModel() {
    this._usageModel = undefined;
  }
  // Temporarily expose input value. Use with caution.
  public get usageModelInput() {
    return this._usageModel;
  }

  // worker_id - computed: false, optional: false, required: true
  private _workerId?: string; 
  public get workerId() {
    return this.getStringAttribute('worker_id');
  }
  public set workerId(value: string) {
    this._workerId = value;
  }
  // Temporarily expose input value. Use with caution.
  public get workerIdInput() {
    return this._workerId;
  }

  // =========
  // SYNTHESIS
  // =========

  protected synthesizeAttributes(): { [name: string]: any } {
    return {
      account_id: cdktf.stringToTerraform(this._accountId),
      annotations: workerVersionAnnotationsToTerraform(this._annotations.internalValue),
      assets: workerVersionAssetsToTerraform(this._assets.internalValue),
      bindings: cdktf.listMapper(workerVersionBindingsToTerraform, false)(this._bindings.internalValue),
      cache_options: workerVersionCacheOptionsToTerraform(this._cacheOptions.internalValue),
      compatibility_date: cdktf.stringToTerraform(this._compatibilityDate),
      compatibility_flags: cdktf.listMapper(cdktf.stringToTerraform, false)(this._compatibilityFlags),
      containers: cdktf.listMapper(workerVersionContainersToTerraform, false)(this._containers.internalValue),
      deploy: cdktf.booleanToTerraform(this._deploy),
      exports: cdktf.hashMapper(workerVersionExportsToTerraform)(this._exports.internalValue),
      include: cdktf.stringToTerraform(this._include),
      limits: workerVersionLimitsToTerraform(this._limits.internalValue),
      main_module: cdktf.stringToTerraform(this._mainModule),
      migrations: workerVersionMigrationsToTerraform(this._migrations.internalValue),
      modules: cdktf.listMapper(workerVersionModulesToTerraform, false)(this._modules.internalValue),
      package_dependencies: cdktf.listMapper(workerVersionPackageDependenciesToTerraform, false)(this._packageDependencies.internalValue),
      placement: workerVersionPlacementToTerraform(this._placement.internalValue),
      usage_model: cdktf.stringToTerraform(this._usageModel),
      worker_id: cdktf.stringToTerraform(this._workerId),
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
      annotations: {
        value: workerVersionAnnotationsToHclTerraform(this._annotations.internalValue),
        isBlock: true,
        type: "struct",
        storageClassType: "WorkerVersionAnnotations",
      },
      assets: {
        value: workerVersionAssetsToHclTerraform(this._assets.internalValue),
        isBlock: true,
        type: "struct",
        storageClassType: "WorkerVersionAssets",
      },
      bindings: {
        value: cdktf.listMapperHcl(workerVersionBindingsToHclTerraform, false)(this._bindings.internalValue),
        isBlock: true,
        type: "list",
        storageClassType: "WorkerVersionBindingsList",
      },
      cache_options: {
        value: workerVersionCacheOptionsToHclTerraform(this._cacheOptions.internalValue),
        isBlock: true,
        type: "struct",
        storageClassType: "WorkerVersionCacheOptions",
      },
      compatibility_date: {
        value: cdktf.stringToHclTerraform(this._compatibilityDate),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      compatibility_flags: {
        value: cdktf.listMapperHcl(cdktf.stringToHclTerraform, false)(this._compatibilityFlags),
        isBlock: false,
        type: "set",
        storageClassType: "stringList",
      },
      containers: {
        value: cdktf.listMapperHcl(workerVersionContainersToHclTerraform, false)(this._containers.internalValue),
        isBlock: true,
        type: "set",
        storageClassType: "WorkerVersionContainersList",
      },
      deploy: {
        value: cdktf.booleanToHclTerraform(this._deploy),
        isBlock: false,
        type: "simple",
        storageClassType: "boolean",
      },
      exports: {
        value: cdktf.hashMapperHcl(workerVersionExportsToHclTerraform)(this._exports.internalValue),
        isBlock: true,
        type: "map",
        storageClassType: "WorkerVersionExportsMap",
      },
      include: {
        value: cdktf.stringToHclTerraform(this._include),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      limits: {
        value: workerVersionLimitsToHclTerraform(this._limits.internalValue),
        isBlock: true,
        type: "struct",
        storageClassType: "WorkerVersionLimits",
      },
      main_module: {
        value: cdktf.stringToHclTerraform(this._mainModule),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      migrations: {
        value: workerVersionMigrationsToHclTerraform(this._migrations.internalValue),
        isBlock: true,
        type: "struct",
        storageClassType: "WorkerVersionMigrations",
      },
      modules: {
        value: cdktf.listMapperHcl(workerVersionModulesToHclTerraform, false)(this._modules.internalValue),
        isBlock: true,
        type: "set",
        storageClassType: "WorkerVersionModulesList",
      },
      package_dependencies: {
        value: cdktf.listMapperHcl(workerVersionPackageDependenciesToHclTerraform, false)(this._packageDependencies.internalValue),
        isBlock: true,
        type: "list",
        storageClassType: "WorkerVersionPackageDependenciesList",
      },
      placement: {
        value: workerVersionPlacementToHclTerraform(this._placement.internalValue),
        isBlock: true,
        type: "struct",
        storageClassType: "WorkerVersionPlacement",
      },
      usage_model: {
        value: cdktf.stringToHclTerraform(this._usageModel),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
      worker_id: {
        value: cdktf.stringToHclTerraform(this._workerId),
        isBlock: false,
        type: "simple",
        storageClassType: "string",
      },
    };

    // remove undefined attributes
    return Object.fromEntries(Object.entries(attrs).filter(([_, value]) => value !== undefined && value.value !== undefined ))
  }
}
