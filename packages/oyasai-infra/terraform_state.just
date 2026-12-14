# Terraform state in Cloudflare R2 (see createS3Backend in oyasai-cdktf).

bucket := "oyasai-terraform-state"
endpoint := "https://7befe273c79e6f7993c1cd4534d6afff.r2.cloudflarestorage.com"

# List the stacks that have state.
list:
    #!/usr/bin/env bash
    set -euo pipefail
    aws s3api list-objects-v2 \
      --region auto \
      --endpoint-url {{ endpoint }} \
      --bucket {{ bucket }} \
      --output json |
      jq -r '(.Contents // [])[].Key | select(endswith(".tfstate")) | rtrimstr(".tfstate")'

# Delete a stack's state. Only for stacks that were destroyed.
delete stack:
    aws s3 rm \
      --region auto \
      --endpoint-url {{ endpoint }} \
      "s3://{{ bucket }}/{{ stack }}.tfstate"
