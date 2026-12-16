#!/usr/bin/env bash
# Keeps one GitHub issue saying what the balance report finds off target. Takes the directory of the report's parts,
# and needs GH_TOKEN and RUN_URL. It writes only when what's off has changed, so that the issue's notifications mean
# something. Closing the issue as "not planned" accepts what it lists, until that changes.
set -euo pipefail

directory=$1
label=balance-drift

body=""
for part in "$directory"/*-drift.md; do
    [[ -e $part ]] && body+=$(<"$part")$'\n'
done

latest=$(gh issue list --state all --label "$label" --limit 1 --json number,state,stateReason,body)
number=$(jq -r '.[0].number // empty' <<<"$latest")
state=$(jq -r '.[0].state // empty' <<<"$latest")
reason=$(jq -r '.[0].stateReason // empty' <<<"$latest")

if [[ -z $body ]]; then
    if [[ $state == OPEN ]]; then
        gh issue close "$number" --comment "Everything is back on target: $RUN_URL"
    fi
    exit 0
fi

body="The [weekly balance report]($GITHUB_SERVER_URL/$GITHUB_REPOSITORY/blob/master/docs/balance-report.md) finds these off target. Close this as not \
planned to accept them.

$body"
# $(...) drops trailing newlines, on both sides of the comparison
body=$(printf '%s' "$body")
previous=$(jq -r '.[0].body // empty' <<<"$latest" | tr -d '\r')

if [[ $state == OPEN ]]; then
    if [[ $previous != "$body" ]]; then
        gh issue edit "$number" --body "$body"
        gh issue comment "$number" --body "What's off target has changed, and the description is updated: $RUN_URL"
    fi
elif [[ $reason != NOT_PLANNED || $previous != "$body" ]]; then
    gh label create "$label" --color d93f0b --description "Balance is off target" --force
    gh issue create --title "The cricket or its economy is off target" --label "$label" \
        --body "$body"
fi
