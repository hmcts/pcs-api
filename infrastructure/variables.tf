variable "product" {}

variable "component" {}

variable "location" {
  default = "UK South"
}

variable "env" {}

variable "subscription" {}

variable "common_tags" {
  type = map(string)
}

variable "jenkins_AAD_objectId" {
  description = "(Required) The Azure AD object ID of a user, service principal or security group in the Azure Active Directory tenant for the vault. The object ID must be unique for the list of access policies."
}

variable "aks_subscription_id" {}

variable "pgsql_version" {
  description = "The version of PostgreSQL Flexible Server to use."
  type        = string
  default     = "16"
}


variable "document_intelligence_sku" {
  default     = "S0"
  description = "SKU of the Document Intelligence account. F0 is limited to 500 pages a month and two pages per document."
}

variable "preview_subscription_id" {
  default     = "8b6ea922-0862-443e-af15-6056e1c9b9a4"
  description = "Subscription holding the preview AKS network, used in aat only."
}

variable "private_dns_subscription_id" {
  default     = "1baf5470-1c3e-40d3-a6f7-74bfbce4b348"
  description = "Subscription holding the core-infra private DNS zones."
}
