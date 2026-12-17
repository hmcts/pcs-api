output "document_intelligence_endpoint" {
  value = one(flatten(module.document_intelligence[*].cognitive_account_endpoint))
}
