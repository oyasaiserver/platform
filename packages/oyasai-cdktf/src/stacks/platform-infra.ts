import { DnsRecord } from "@oyasaiserver/cdktf-bindings/providers/cloudflare/dns-record";
import { CloudflareProvider } from "@oyasaiserver/cdktf-bindings/providers/cloudflare/provider";
import { R2Bucket } from "@oyasaiserver/cdktf-bindings/providers/cloudflare/r2-bucket";
import { DataUptimerobotAllAlertContacts } from "@oyasaiserver/cdktf-bindings/providers/uptimerobot/data-uptimerobot-all-alert-contacts";
import { Monitor } from "@oyasaiserver/cdktf-bindings/providers/uptimerobot/monitor";
import { UptimerobotProvider } from "@oyasaiserver/cdktf-bindings/providers/uptimerobot/provider";
import { TerraformIterator } from "cdktf";
import type { Construct } from "constructs";
import type { CommonInfra } from "./common-infra.ts";
import { OyasaiPlatformTerraformStack } from "./oyasai-terraform-stack.ts";

type Props = {
  commonInfra: CommonInfra;
};

export class PlatformInfra extends OyasaiPlatformTerraformStack {
  public readonly ipv4 = "218.228.161.128";

  public readonly r2Bucket: R2Bucket;
  public readonly rootDnsRecord: DnsRecord;

  public constructor(
    scope: Construct,
    id: string,
    environment: string,
    { commonInfra }: Props,
  ) {
    super(scope, id, environment);

    this.createS3Backend();

    new CloudflareProvider(this, this.t("cloudflare-provider"));

    const { oyasaiIoZone, oyasaiIoRegistrarDomain } = commonInfra;

    this.r2Bucket = new R2Bucket(this, this.t("r2-bucket"), {
      accountId: commonInfra.cloudflareAccountId,
      name: `oyasai-${this.t("platform")}`,
      // If master, pick the closest to on-prem server location, otherwise use
      // the most popular location for GitHub Action runners.
      location: this.isMaster ? "apac" : "enam",
    });

    // TODO: centralize to vanity domains
    this.rootDnsRecord = new DnsRecord(this, this.t("root-dns-record"), {
      ttl: 1, // automatic
      zoneId: oyasaiIoZone.id,
      name: this.isMaster
        ? oyasaiIoRegistrarDomain
        : `${this.environment}.${oyasaiIoRegistrarDomain}`,
      type: "A",
      proxied: false,
      content: this.ipv4,
    });

    if (this.isMaster) {
      // Proxy to our seesaawiki. Implicitly reserves `wiki.oyasai.io`.
      // TODO: centralize to vanity domains
      new DnsRecord(this, "seesaawiki-cname-dns-record", {
        ttl: 1, // automatic
        zoneId: oyasaiIoZone.id,
        name: "wiki",
        type: "CNAME",
        proxied: true,
        content: "wiki-01.seesaawiki.jp",
      });

      this.createUptimeMonitors(oyasaiIoRegistrarDomain);
    }
  }

  private createUptimeMonitors(domain: string): void {
    new UptimerobotProvider(this, "uptimerobot-provider");

    const alertContacts = new DataUptimerobotAllAlertContacts(
      this,
      "uptimerobot-alert-contacts",
      { status: "active" },
    );

    const monitorDefaults = {
      // Free plan minimum
      interval: 5 * 60,
      // Free plan only allows an immediate, single notification.
      assignedAlertContacts: TerraformIterator.fromList(
        alertContacts.ids,
      ).forExpressionForList(
        "{ alert_contact_id = val, threshold = 0, recurrence = 0 }",
      ),
    } as const;

    new Monitor(this, "on-prem-ping-monitor", {
      ...monitorDefaults,
      name: "On-prem ping",
      type: "PING",
      url: this.ipv4,
    });

    new Monitor(this, "minecraft-java-monitor", {
      ...monitorDefaults,
      name: "Minecraft Java",
      type: "PORT",
      url: domain,
      port: 25565,
    });

    new Monitor(this, "oyasai-web-monitor", {
      ...monitorDefaults,
      name: "oyasai.io",
      type: "HTTP",
      url: `https://${domain}`,
      sslExpirationReminder: true,
    });
  }
}
