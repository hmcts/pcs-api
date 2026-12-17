provider "azurerm" {
  features {}
  alias                           = "private_dns"
  subscription_id                 = var.private_dns_subscription_id
  resource_provider_registrations = "none"
}

locals {
  document_intelligence_enabled = var.env == "aat"
  document_intelligence_name    = "${var.product}-document-intelligence-${var.env}"
}

data "azurerm_user_assigned_identity" "pcs" {
  count               = local.document_intelligence_enabled ? 1 : 0
  name                = "${var.product}-${var.env}-mi"
  resource_group_name = "managed-identities-${var.env}-rg"
}

data "azurerm_subnet" "document_intelligence_private_endpoint" {
  count                = local.document_intelligence_enabled ? 1 : 0
  name                 = "core-infra-subnet-2-${var.env}"
  resource_group_name  = "core-infra-${var.env}"
  virtual_network_name = "core-infra-vnet-${var.env}"
}

module "document_intelligence" {
  count  = local.document_intelligence_enabled ? 1 : 0
  source = "git@github.com:hmcts/terraform-module-ai-services?ref=main"

  providers = {
    azurerm.private_dns = azurerm.private_dns
  }

  env         = var.env
  product     = var.product
  project     = "cft"
  component   = "document-intelligence"
  common_tags = var.common_tags

  existing_resource_group_name = "${var.product}-${var.env}"
  location                     = var.location

  create_ai_foundry             = false
  create_ml_workspace           = false
  create_content_safety_account = false
  create_storage_account        = false
  create_cognitive_account      = true

  existing_cognitive_account_name = local.document_intelligence_name
  cognitive_account_kind          = "FormRecognizer"
  cognitive_account_sku           = var.document_intelligence_sku

  cognitive_account_local_auth_enabled                 = false
  public_network_access_cognitive                      = false
  cognitive_account_network_acls_default_action        = "Deny"
  cognitive_account_outbound_network_access_restricted = true

  enable_managed_network = true
  subnet_id              = data.azurerm_subnet.document_intelligence_private_endpoint[0].id
  cognitive_private_dns_zone_ids = [
    "/subscriptions/${var.private_dns_subscription_id}/resourceGroups/core-infra-intsvc-rg/providers/Microsoft.Network/privateDnsZones/privatelink.cognitiveservices.azure.com"
  ]
}

resource "azurerm_role_assignment" "document_intelligence_user" {
  count                = local.document_intelligence_enabled ? 1 : 0
  scope                = module.document_intelligence[0].cognitive_account_id
  role_definition_name = "Cognitive Services User"
  principal_id         = data.azurerm_user_assigned_identity.pcs[0].principal_id
}
