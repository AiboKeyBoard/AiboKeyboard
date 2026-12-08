import json
from pathlib import Path

from app.providers.languages import LLM_LANGUAGES

DATASET = json.loads((Path(__file__).parent / "quality" / "dataset.json").read_text(encoding="utf-8"))
CODES = {lang.code for lang in LLM_LANGUAGES}

REQUIRED_CATEGORIES = {
    "sinhala_script", "singlish", "english", "japanese", "tamil", "spanish", "code_switching", "informal",
    "formal", "question", "idiom", "slang", "negation", "dates", "numbers_urls", "names", "medical",
}


def test_dataset_is_well_formed():
    ids = [case["id"] for case in DATASET["cases"]]
    assert len(ids) == len(set(ids))
    for case in DATASET["cases"]:
        assert case["text"].strip() and case["reference"].strip()
        assert case["target"] in CODES
        assert case["source"] == "auto" or case["source"] in CODES
        for token in case.get("must_contain", []):
            assert token in case["text"], f"{case['id']}: must_contain token absent from source"


def test_dataset_covers_required_categories():
    assert REQUIRED_CATEGORIES <= {case["category"] for case in DATASET["cases"]}
