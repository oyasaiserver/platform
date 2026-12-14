import { CloudflareProvider } from "@oyasaiserver/cdktf-bindings/providers/cloudflare/provider";
import { NotificationPolicy } from "@oyasaiserver/cdktf-bindings/providers/cloudflare/notification-policy";
import { Zone } from "@oyasaiserver/cdktf-bindings/providers/cloudflare/zone";
import type { Construct } from "constructs";
import { OyasaiTerraformStack } from "./oyasai-terraform-stack.ts";

export class CommonInfra extends OyasaiTerraformStack {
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

    new NotificationPolicy(this, "spend-budget-notification-policy", {
      accountId: this.cloudflareAccountId,
      name: "Usage spend over $10",
      alertType: "billing_budget_alert",
      enabled: true,
      filters: {
        totalSpendDollars: ["10"],
      },
      mechanisms: {
        email: [{ id: "me@shunueda.org" }],
      },
    });
  }
}
