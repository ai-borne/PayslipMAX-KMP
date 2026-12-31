#!/bin/sh
# Reads the pre-push ref lines on stdin and prints "docs-only" or "full" (owner-approved rules, plan 17 P1c).
# "docs-only" means every file in every pushed range is CLAUDE.md or a .md under docs/, outside docs/Plan/rule_cards/
# (the Claim Guide builds from that folder). A new branch, a rewritten or unknown history, or any doubt is "full".
zero="0000000000000000000000000000000000000000"

full() {
    echo "full"
    exit 0
}

seen=0
while read -r local_ref local_sha remote_ref remote_sha; do
    [ "$local_sha" = "$zero" ] && continue
    [ "$remote_sha" = "$zero" ] && full
    git merge-base --is-ancestor "$remote_sha" "$local_sha" 2>/dev/null || full
    # --no-renames: a source file moved into docs/ must still show up under its old path.
    files=$(git diff --name-only --no-renames "$remote_sha" "$local_sha") || full
    [ -n "$files" ] || full
    other=$(echo "$files" | grep -vE '^(CLAUDE\.md|docs/.*\.md)$')
    guide=$(echo "$files" | grep -E '^docs/Plan/rule_cards/')
    [ -z "$other$guide" ] || full
    seen=1
done
[ $seen -eq 1 ] || full
echo "docs-only"
