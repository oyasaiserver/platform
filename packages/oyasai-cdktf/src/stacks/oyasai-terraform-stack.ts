import { S3Backend, TerraformStack } from "cdktf";
import { Construct } from "constructs";

const CLOUDFLARE_ACCOUNT_ID = "7befe273c79e6f7993c1cd4534d6afff";
export const STATE_BUCKET = "oyasai-terraform-state";

/**
 * An opinionated stack for managing Oyasai infrastructure.
 */
export abstract class OyasaiTerraformStack extends TerraformStack {
  protected readonly id: string;

  protected constructor(scope: Construct, id: string) {
    super(scope, id);
    this.id = id;
  }

  t(...fragments: string[]): string {
    return fragments.join("-");
  }

  protected createS3Backend(): S3Backend {
    const backend = new S3Backend(this, {
      bucket: STATE_BUCKET,
      key: `${this.id}.tfstate`,
      region: "auto",
      endpoints: {
        s3: `https://${CLOUDFLARE_ACCOUNT_ID}.r2.cloudflarestorage.com`,
      },
      usePathStyle: true,
      skipCredentialsValidation: true,
      skipRegionValidation: true,
      skipRequestingAccountId: true,
      skipMetadataApiCheck: true,
      skipS3Checksum: true,
    });
    // Not exposed by cdktf 0.21. R2 supports the conditional writes it needs.
    backend.addOverride("use_lockfile", true);
    return backend;
  }
}

/**
 * OyasaiTerraformStack with environment.
 */
export abstract class OyasaiPlatformTerraformStack extends OyasaiTerraformStack {
  protected readonly environment: string;
  protected readonly isMaster: boolean;

  constructor(scope: Construct, id: string, environment: string) {
    super(scope, id);
    this.environment = environment;
    this.isMaster = this.environment === "master";
  }

  override t(...fragments: string[]): string {
    return super.t(this.environment, ...fragments);
  }
}
