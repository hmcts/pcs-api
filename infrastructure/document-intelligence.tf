locals {
  document_intelligence_enabled = var.env == "aat"
  document_intelligence_name    = "${var.product}-document-intelligence-${var.env}"
  cognitive_private_dns_zone_ids = [
    "/subscriptions/${var.private_dns_subscription_id}/resourceGroups/core-infra-intsvc-rg/providers/Microsoft.Network/privateDnsZones/privatelink.cognitiveservices.azure.com"
  ]
}

data "azurerm_resource_group" "pcs" {
  count = local.document_intelligence_enabled ? 1 : 0
  name  = "${var.product}-${var.env}"
}

data "azurerm_user_assigned_identity" "pcs" {
  count               = local.document_intelligence_enabled ? 1 : 0
  name                = "${var.product}-${var.env}-mi"
  resource_group_name = "managed-identities-${var.env}-rg"
}

data "azurerm_subnet" "private_endpoints" {
  count                = local.document_intelligence_enabled ? 1 : 0
  provider             = azurerm.postgres_network
  name                 = "private-endpoints"
  virtual_network_name = "cft-${var.env}-vnet"
  resource_group_name  = "cft-${var.env}-network-rg"
}

module "document_intelligence" {
  count  = local.document_intelligence_enabled ? 1 : 0
  source = "git@github.com:hmcts/terraform-module-ai-services?ref=main"

  providers = {
    azurerm.private_dns = azurerm
  }

  env         = var.env
  product     = var.product
  project     = "cft"
  component   = "document-intelligence"
  common_tags = var.common_tags

  existing_resource_group_name = data.azurerm_resource_group.pcs[0].name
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
}

resource "azurerm_private_endpoint" "document_intelligence" {
  count               = local.document_intelligence_enabled ? 1 : 0
  provider            = azurerm.postgres_network
  name                = "${local.document_intelligence_name}-pe"
  resource_group_name = "cft-${var.env}-network-rg"
  location            = var.location
  subnet_id           = data.azurerm_subnet.private_endpoints[0].id
  tags                = var.common_tags

  private_service_connection {
    name                           = "${local.document_intelligence_name}-psc"
    is_manual_connection           = false
    private_connection_resource_id = module.document_intelligence[0].cognitive_account_id
    subresource_names              = ["account"]
  }

  private_dns_zone_group {
    name                 = "endpoint-dnszonegroup"
    private_dns_zone_ids = local.cognitive_private_dns_zone_ids
  }
}

resource "azurerm_role_assignment" "document_intelligence_user" {
  count                = local.document_intelligence_enabled ? 1 : 0
  scope                = module.document_intelligence[0].cognitive_account_id
  role_definition_name = "Cognitive Services User"
  principal_id         = data.azurerm_user_assigned_identity.pcs[0].principal_id
}
