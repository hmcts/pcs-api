output "document_intelligence_endpoint" {
  value = one(module.document_intelligence[*].cognitive_account_endpoint[0])
}
