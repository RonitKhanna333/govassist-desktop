"""Copy the committed, built rule data from the GovAssist Python repo.

    python tools/sync_data.py <path-to-govassist-repo>

The desktop app never re-derives rules: it reads the same build output
(rules.v1.json, clauses.jsonl, attributes.json) the web app serves, so a
verdict can only differ if the Java engine differs. Also writes
src/test/resources/parity.json: verdicts the Python engine gives for
generated profiles, which ParityTest requires the Java engine to match.
"""
import json
import random
import shutil
import sys
from pathlib import Path

HIDDEN = {"demo-scheme"}   # the Python app hides it too
here = Path(__file__).resolve().parents[1]
src = Path(sys.argv[1]).resolve()
res = here / "src" / "main" / "resources"

slugs = sorted(d.name for d in (src / "data" / "schemes").iterdir()
               if d.name not in HIDDEN and (d / "build" / "rules.v1.json").exists())
shutil.rmtree(res / "schemes", ignore_errors=True)
for slug in slugs:
    out = res / "schemes" / slug
    out.mkdir(parents=True)
    shutil.copy(src / "data" / "schemes" / slug / "build" / "rules.v1.json", out / "rules.json")
    shutil.copy(src / "data" / "schemes" / slug / "build" / "clauses.jsonl", out / "clauses.jsonl")
(res / "schemes" / "index.json").write_text(json.dumps(slugs), encoding="utf-8")
shutil.copy(src / "data" / "attributes.json", res / "attributes.json")

# -- parity fixtures from the Python engine ---------------------------------
sys.path.insert(0, str(src))
from api.rules.engine import decide  # noqa: E402

attrs = json.loads((src / "data" / "attributes.json").read_text(encoding="utf-8"))
rng = random.Random(7)


def candidates(name):
    spec = attrs[name]
    if "value" in spec:
        top = spec["value"].get("max", 80)
        return [0, 1, 2, 10, 18, 30, 40, 59, 60, 70, 80, 100] if top >= 80 else [0, 5, 10, top]
    if "affirmative_is" in spec:
        return [spec["affirmative_is"], "__other__"]
    return [True, False]


def greedy(slug, reads):
    """A profile built to keep the verdict alive, so ELIGIBLE and mixed
    cases are covered too -- pure random profiles are almost all denials."""
    profile = {}
    for a in rng.sample(reads, len(reads)):
        options = candidates(a)
        rng.shuffle(options)
        for v in options:
            if decide(slug, {**profile, a: v}, src).verdict.value != "NOT_ELIGIBLE":
                profile[a] = v
                break
        else:
            profile[a] = options[0]
    return profile


cases = []
for slug in slugs:
    reads = sorted({a for c in json.loads((res / "schemes" / slug / "rules.json")
                                          .read_text(encoding="utf-8"))["conditions"]
                    for a in c["reads"]})
    for i in range(80):
        full = greedy(slug, reads) if i % 2 else {a: rng.choice(candidates(a)) for a in reads}
        profile = {a: v for a, v in full.items() if rng.random() < 0.8}
        r = decide(slug, profile, src)
        cases.append({"scheme": slug, "profile": profile, "verdict": r.verdict.value,
                      "missing": r.missing_attributes,
                      "cited": [c.clause_id for c in r.citations],
                      "failed": [c.clause_id for c in r.failed_citations]})
(here / "src" / "test" / "resources").mkdir(parents=True, exist_ok=True)
(here / "src" / "test" / "resources" / "parity.json").write_text(
    json.dumps(cases, ensure_ascii=False), encoding="utf-8")
print(f"{len(slugs)} schemes, {len(cases)} parity cases")
