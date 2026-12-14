import { CloudflareProvider } from "@oyasaiserver/cdktf-bindings/providers/cloudflare/provider";
import { Zone } from "@oyasaiserver/cdktf-bindings/providers/cloudflare/zone";
import type { Construct } from "constructs";
import { OyasaiTerraformStack } from "./oyasai-terraform-stack.ts";

export class CommonInfra extends OyasaiTerraformStack {
  readonly cloudflareAccountId = "7befe273c79e6f7993c1cd4534d6afff";

  readonly oyasaiIoRegistrarDomain = "oyasai.io" as string;
  readonly oyasaiIoZone: Zone;

  constructor(scope: Construct, id: string) {
    super(scope, id);

    this.createS3Backend();

    new CloudflareProvider(this, this.t("cloudflare-provider"));

    this.oyasaiIoZone = new Zone(this, "oyasai-io-zone", {
      account: {
        id: this.cloudflareAccountId,
      },
      name: this.oyasaiIoRegistrarDomain,
      type: "full",
    });
  }
}
