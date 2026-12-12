# Commerce QA strategy

Status: planned; no execution results yet.

## Scope
inventory, orders, payment rollback.

## Acceptance criteria
- Executable service and documented API contracts.
- Positive, negative, boundary and integration tests with reproducible fixtures.
- Postman collection executed with Newman in CI.
- SOAP envelope, schema and fault validation where applicable.
- Record actual versus expected results and reproducible defect evidence.
- Publish CI test reports; do not claim passing results until execution succeeds.

Use synthetic data only. No production credentials or external production targets.
