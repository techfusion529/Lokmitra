"""Deterministic scheme eligibility engine evaluating official rules against unified UserDocument evidence."""

from __future__ import annotations

import re
from datetime import datetime, timezone
from typing import Any

from app.integrations.sandbox_digilocker.capabilities import normalize_document_type
from app.integrations.sandbox_digilocker.schemas import (
    CriterionEvaluation,
    EligibilityReportResponse,
)
from app.models.user_document import UserDocument
from app.services.document_extraction import NON_DOMICILE_DOC_TYPES
from app.services.document_verification import FAMILY_LEVEL_DOC_TYPES, name_similarity
from app.services.scheme_catalog import SchemeDefinition, get_scheme_definition


class DeterministicEligibilityService:
    """Evaluates scheme eligibility strictly from rules and extracted/verified evidence.

    Separate from document readiness: a citizen may be eligible based on available facts
    while still missing documents for application submission.
    """

    def __init__(self, name_match_tolerance: float = 0.8) -> None:
        self._name_match_tolerance = name_match_tolerance

    def evaluate(self, scheme_id: str, documents: list[UserDocument]) -> EligibilityReportResponse:
        scheme = get_scheme_definition(scheme_id)
        if scheme is None:
            raise KeyError(f"Unknown scheme_id: {scheme_id}")
        return self.evaluate_definition(scheme, documents)

    def evaluate_definition(
        self,
        scheme: SchemeDefinition,
        documents: list[UserDocument],
    ) -> EligibilityReportResponse:
        now = datetime.now(timezone.utc)
        usable_docs = [
            doc for doc in documents
            if doc.deleted_at is None and doc.status not in {"rejected"} and doc.verification_status != "expired"
        ]

        present_types = {normalize_document_type(d.document_type) for d in usable_docs}
        available_docs = [
            req.display_name
            for req in scheme.document_requirements
            if normalize_document_type(req.document_type) in present_types
        ]
        missing_docs = [
            req.display_name
            for req in scheme.document_requirements
            if req.mandatory and normalize_document_type(req.document_type) not in present_types
        ]

        field_candidates: dict[str, list[tuple[Any, UserDocument]]] = {}
        for doc in usable_docs:
            norm_doc_type = normalize_document_type(doc.document_type)
            for key, val in (doc.extracted_data or {}).items():
                if val is None or val == "":
                    continue
                # Never use education board / PAN / bank location as the citizen's domicile_state.
                if key == "domicile_state" and norm_doc_type in NON_DOMICILE_DOC_TYPES:
                    continue
                # Household certificates (income / ration card) are often in a parent's name;
                # do not treat them as conflicting with the applicant's personal ID name.
                if key == "holder_name" and norm_doc_type in FAMILY_LEVEL_DOC_TYPES:
                    continue
                field_candidates.setdefault(key, []).append((val, doc))

        contradictions: list[str] = []
        criteria_results: list[CriterionEvaluation] = []
        has_not_satisfied = False
        has_missing = False
        has_pending_review = False

        for rule in scheme.rules:
            candidates = field_candidates.get(rule.field_name, [])
            if not candidates:
                has_missing = True
                criteria_results.append(
                    CriterionEvaluation(
                        criterion_id=rule.criterion_id,
                        requirement=rule.requirement,
                        extracted_value=None,
                        evidence_source=None,
                        verification_status="missing",
                        result="evidence_missing",
                        explanation=(
                            f"Missing evidence for {rule.required_doc_label}. "
                            "Missing information is not treated as ineligibility."
                        ),
                    )
                )
                continue

            if _has_field_contradiction(
                rule.field_name,
                [val for val, _ in candidates],
                name_match_tolerance=self._name_match_tolerance,
            ):
                has_pending_review = True
                msg = (
                    f"Contradictory values found for '{rule.field_name}': "
                    f"{sorted(str(v) for v, _ in candidates)}"
                )
                contradictions.append(msg)
                first_val, first_doc = candidates[0]
                criteria_results.append(
                    CriterionEvaluation(
                        criterion_id=rule.criterion_id,
                        requirement=rule.requirement,
                        extracted_value=first_val,
                        evidence_source=f"{first_doc.document_type} ({first_doc.source})",
                        verification_status="manual_review",
                        result="verification_pending",
                        explanation=msg,
                    )
                )
                continue

            value, source_doc = sorted(
                candidates,
                key=lambda item: _status_priority(item[1].status),
                reverse=True,
            )[0]

            if source_doc.status in {"manual_review", "processing", "pending"}:
                has_pending_review = True
                criteria_results.append(
                    CriterionEvaluation(
                        criterion_id=rule.criterion_id,
                        requirement=rule.requirement,
                        extracted_value=value,
                        evidence_source=f"{source_doc.document_type} ({source_doc.source})",
                        verification_status=source_doc.verification_status,
                        result="verification_pending",
                        explanation="Evidence requires manual review before a final determination.",
                    )
                )
                continue

            passed = _evaluate_rule(value, rule.operator, rule.expected_value)
            if passed:
                criteria_results.append(
                    CriterionEvaluation(
                        criterion_id=rule.criterion_id,
                        requirement=rule.requirement,
                        extracted_value=value,
                        evidence_source=f"{source_doc.document_type} ({source_doc.source})",
                        verification_status=source_doc.verification_status,
                        result="satisfied",
                        explanation=f"Value '{value}' satisfies requirement ({rule.requirement}).",
                    )
                )
            else:
                has_not_satisfied = True
                criteria_results.append(
                    CriterionEvaluation(
                        criterion_id=rule.criterion_id,
                        requirement=rule.requirement,
                        extracted_value=value,
                        evidence_source=f"{source_doc.document_type} ({source_doc.source})",
                        verification_status=source_doc.verification_status,
                        result="not_satisfied",
                        explanation=f"Value '{value}' does not meet requirement ({rule.requirement}).",
                    )
                )

        if has_pending_review or contradictions:
            outcome = "manual_review_required"
        elif has_not_satisfied:
            outcome = "ineligible"
        elif has_missing:
            outcome = "insufficient_evidence"
        else:
            outcome = "eligible"

        return EligibilityReportResponse(
            scheme_id=scheme.scheme_id,
            scheme_name=scheme.name,
            outcome=outcome,
            required_documents=scheme.required_documents,
            available_documents=available_docs,
            missing_documents=missing_docs,
            contradictions=contradictions,
            criteria=criteria_results,
            evaluated_at=now,
        )


def _status_priority(status: str) -> int:
    return {
        "verified": 4,
        "uploaded": 2,
        "manual_review": 1,
        "processing": 0,
    }.get(status, 0)


def _normalize_cmp(value: Any, field_name: str = "") -> str:
    if isinstance(value, (int, float)):
        return str(float(value))
    text = str(value).strip().lower()
    if field_name == "domicile_state":
        # Treat "TAMILNADU" and "Tamil Nadu" identically.
        return re.sub(r"[^a-z]", "", text)
    return " ".join(text.split())


def _has_field_contradiction(
    field_name: str,
    values: list[Any],
    name_match_tolerance: float = 0.8,
) -> bool:
    if len(values) <= 1:
        return False
    if field_name == "holder_name":
        str_values = [str(v) for v in values if str(v).strip()]
        for i in range(len(str_values)):
            for j in range(i + 1, len(str_values)):
                if name_similarity(str_values[i], str_values[j]) < name_match_tolerance:
                    return True
        return False
    return len({_normalize_cmp(v, field_name) for v in values}) > 1


def _evaluate_rule(actual: Any, operator: str, expected: Any) -> bool:
    if operator == "exists":
        return actual is not None and str(actual).strip() != ""
    if operator == "eq":
        return str(actual).strip().lower() == str(expected).strip().lower()
    if operator == "lte":
        try:
            return float(actual) <= float(expected)
        except (TypeError, ValueError):
            return False
    if operator == "gte":
        try:
            return float(actual) >= float(expected)
        except (TypeError, ValueError):
            return False
    return False
