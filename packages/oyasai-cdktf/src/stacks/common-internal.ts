import { CloudflareProvider } from "@oyasaiserver/cdktf-bindings/providers/cloudflare/provider";
import { R2Bucket } from "@oyasaiserver/cdktf-bindings/providers/cloudflare/r2-bucket";
import { R2BucketLifecycle } from "@oyasaiserver/cdktf-bindings/providers/cloudflare/r2-bucket-lifecycle";
import { R2CustomDomain } from "@oyasaiserver/cdktf-bindings/providers/cloudflare/r2-custom-domain";
import { ActionsOrganizationVariable } from "@oyasaiserver/cdktf-bindings/providers/github/actions-organization-variable";
import { ActionsSecret } from "@oyasaiserver/cdktf-bindings/providers/github/actions-secret";
import { BranchDefault } from "@oyasaiserver/cdktf-bindings/providers/github/branch-default";
import { DependabotSecret } from "@oyasaiserver/cdktf-bindings/providers/github/dependabot-secret";
import { GithubProvider } from "@oyasaiserver/cdktf-bindings/providers/github/provider";
import { Repository } from "@oyasaiserver/cdktf-bindings/providers/github/repository";
import { RepositoryRuleset } from "@oyasaiserver/cdktf-bindings/providers/github/repository-ruleset";
import { WorkflowRepositoryPermissions } from "@oyasaiserver/cdktf-bindings/providers/github/workflow-repository-permissions";
import type { Construct } from "constructs";
import { DAY_IN_SECONDS, mustEnv } from "../helpers.ts";
import type { CommonInfra } from "./common-infra.ts";
import { OyasaiTerraformStack } from "./oyasai-terraform-stack.ts";

type Props = {
  commonInfra: CommonInfra;
};

export class CommonInternal extends OyasaiTerraformStack {
  constructor(scope: Construct, id: string, { commonInfra }: Props) {
    super(scope, id);

    const backend = this.createS3Backend();

    new CloudflareProvider(this, this.t("cloudflare-provider"));

    const { oyasaiIoRegistrarDomain, oyasaiIoZone } = commonInfra;

    // Holds every stack's state, including this one's.
    new R2Bucket(this, "terraform-state-r2-bucket", {
      accountId: this.cloudflareAccountId,
      // Bucket name is hidden 🤷
      name: backend.toTerraform().terraform.backend.s3.bucket,
      // Most popular location for GitHub Action runners
      location: "enam",
      // DANGER: never destroy the state bucket.
      lifecycle: {
        preventDestroy: true,
      },
    });

    const nixCacheBucket = new R2Bucket(this, "nix-cache-r2-bucket", {
      accountId: this.cloudflareAccountId,
      name: "nix-cache",
      // Most popular location for GitHub Action runners
      location: "enam",
    });

    const nixCacheExpirationDays = 7;

    new R2BucketLifecycle(this, this.t("nix-cache-r2-bucket-lifecycle"), {
      accountId: this.cloudflareAccountId,
      bucketName: nixCacheBucket.name,
      rules: [
        {
          id: `Expire all cache after ${nixCacheExpirationDays} days`,
          enabled: true,
          conditions: {
            prefix: "", // everything
          },
          // S3 lifecycle expiry is based on upload time, not last access. Since
          // `nix copy` skips entries that already exist, timestamps are never
          // refreshed on reuse. Run `nix copy --force` periodically to reset
          // object age and avoid eviction.
          deleteObjectsTransition: {
            condition: {
              type: "Age",
              maxAge: nixCacheExpirationDays * DAY_IN_SECONDS,
            },
          },
        },
      ],
    });

    // Practically read-only because Cloudflare limits upload to 100MB for
    // "proxied" domains. - shun 2026-04
    //
    // https://developers.cloudflare.com/support/troubleshooting/http-status-codes/4xx-client-error/error-413/#cloudflare-specific-information
    const nixCacheCustomDomain = new R2CustomDomain(
      this,
      "nix-cache-r2-custom-domain",
      {
        accountId: this.cloudflareAccountId,
        bucketName: nixCacheBucket.name,
        domain: `nix-cache.${oyasaiIoRegistrarDomain}`,
        enabled: true,
        zoneId: oyasaiIoZone.id,
      },
    );

    new GithubProvider(this, "github-provider", {
      // Required for app auth
      owner: "oyasaiserver",
      // Must pass empty object for app auth
      // @ts-expect-error https://github.com/hashicorp/terraform-plugin-sdk/issues/142
      appAuth: {},
    });

    const platformRepository = new Repository(
      this,
      this.t("platform-repository"),
      {
        name: "platform",
        description: "OyasaiServer monorepo",
        visibility: "public",
        // Portals
        hasIssues: true,
        hasDiscussions: false,
        hasProjects: false,
        hasWiki: false,
        // PR commit config
        allowMergeCommit: false,
        allowSquashMerge: true,
        allowRebaseMerge: false,
        allowAutoMerge: true,
        squashMergeCommitTitle: "PR_TITLE",
        squashMergeCommitMessage: "PR_BODY",
        deleteBranchOnMerge: true,
        allowUpdateBranch: true,
        // DANGER: never destroy the repository.
        lifecycle: {
          preventDestroy: true,
        },
      },
    );

    new BranchDefault(this, this.t("platform-default-branch"), {
      repository: platformRepository.name,
      branch: "master",
      // DANGER: never destroy the default branch.
      lifecycle: {
        preventDestroy: true,
      },
    });

    new RepositoryRuleset(
      this,
      this.t("platform-protect-master-repository-ruleset"),
      {
        enforcement: "active",
        name: "protect-master",
        rules: {
          pullRequest: {
            allowedMergeMethods: ["squash"],
            requiredReviewThreadResolution: true,
            // Allow merge without an approval, unless protected by CODEOWNER
            requireCodeOwnerReview: true,
            requiredApprovingReviewCount: 0,
          },
          deletion: true,
          requiredStatusChecks: {
            requiredCheck: [
              "nocommit",
              "merging-into-master",
              "pr-title",
              "nix-flake-health",
              "nix-flake-check (macos-latest)",
              "nix-flake-check (ubuntu-latest)",
              "nix-devshell (macos-latest)",
              "nix-devshell (ubuntu-latest)",
            ].map((context) => ({ context })),
          },
        },
        target: "branch",
        conditions: {
          refName: {
            exclude: [],
            include: ["~DEFAULT_BRANCH"],
          },
        },
        bypassActors: [
          {
            actorType: "OrganizationAdmin",
            bypassMode: "always",
          },
        ],
        repository: platformRepository.name,
      },
    );

    new ActionsOrganizationVariable(
      this,
      this.t("nix-cache-public-key-actions-org-variable"),
      {
        variableName: "NIX_CACHE_PUBLIC_KEY",
        value: mustEnv("NIX_CACHE_PUBLIC_KEY"),
        visibility: "all",
      },
    );

    new ActionsOrganizationVariable(
      this,
      this.t("nix-cache-substituter-actions-org-variable"),
      {
        variableName: "NIX_CACHE_SUBSTITUTER",
        value: `s3://${nixCacheBucket.name}?endpoint=${this.cloudflareAccountId}.r2.cloudflarestorage.com&compression=zstd`,
        visibility: "all",
      },
    );

    // Anonymous read access via the custom domain. The S3 endpoint above
    // always requires credentials, so it is only used for uploads.
    new ActionsOrganizationVariable(
      this,
      this.t("public-nix-cache-substituter-actions-org-variable"),
      {
        variableName: "PUBLIC_NIX_CACHE_SUBSTITUTER",
        value: `https://${nixCacheCustomDomain.domain}`,
        visibility: "all",
      },
    );

    // Pushes, PRs and merges made with GITHUB_TOKEN don't trigger workflows, so
    // bot automation authenticates as this app instead. Dependabot-triggered
    // runs only see Dependabot secrets.
    for (const secretName of ["CI_BOT_APP_ID", "CI_BOT_APP_PRIVATE_KEY"]) {
      const secret = {
        repository: platformRepository.name,
        secretName,
        value: mustEnv(secretName),
      };
      new ActionsSecret(
        this,
        this.t(`platform-${secretName}-actions-secret`),
        secret,
      );
      new DependabotSecret(
        this,
        this.t(`platform-${secretName}-dependabot-secret`),
        secret,
      );
    }

    new WorkflowRepositoryPermissions(
      this,
      this.t("platform-workflow-repository-permission"),
      {
        repository: platformRepository.name,
        defaultWorkflowPermissions: "write",
        canApprovePullRequestReviews: true,
      },
    );
  }
}
