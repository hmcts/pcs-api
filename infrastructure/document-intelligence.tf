provider "azurerm" {
  features {}
  alias                           = "aks"
  subscription_id                 = var.aks_subscription_id
  resource_provider_registrations = "none"
}

provider "azurerm" {
  features {}
  alias                           = "aks_preview"
  subscription_id                 = var.env == "aat" ? var.preview_subscription_id : var.aks_subscription_id
  resource_provider_registrations = "none"
}

locals {
  document_intelligence_name = "${var.product}-document-intelligence-${var.env}"
  cognitive_private_dns_zone_ids = [
    "/subscriptions/${var.private_dns_subscription_id}/resourceGroups/core-infra-intsvc-rg/providers/Microsoft.Network/privateDnsZones/privatelink.cognitiveservices.azure.com"
  ]
}

data "azurerm_resource_group" "pcs" {
  name = "${var.product}-${var.env}"
}

data "azurerm_application_insights" "pcs" {
  name                = "${var.product}-${var.env}"
  resource_group_name = data.azurerm_resource_group.pcs.name
}

data "azurerm_user_assigned_identity" "pcs" {
  name                = "${var.product}-${var.env}-mi"
  resource_group_name = "managed-identities-${var.env}-rg"
}

data "azurerm_subnet" "private_endpoints" {
  provider             = azurerm.aks
  name                 = "private-endpoints"
  virtual_network_name = "cft-${var.env}-vnet"
  resource_group_name  = "cft-${var.env}-network-rg"
}

data "azurerm_subnet" "preview_private_endpoints" {
  count                = var.env == "aat" ? 1 : 0
  provider             = azurerm.aks_preview
  name                 = "private-endpoints"
  virtual_network_name = "cft-preview-vnet"
  resource_group_name  = "cft-preview-network-rg"
}

module "document_intelligence" {
  source = "git@github.com:hmcts/terraform-module-ai-services?ref=main"

  providers = {
    azurerm.private_dns = azurerm
  }

  env         = var.env
  product     = var.product
  project     = "cft"
  component   = "document-intelligence"
  common_tags = var.common_tags

  existing_resource_group_name = data.azurerm_resource_group.pcs.name
  location                     = var.location
  key_vault_id                 = data.azurerm_key_vault.pcs_key_vault.id
  application_insights_id      = data.azurerm_application_insights.pcs.id

  create_ai_foundry             = false
  create_ml_workspace           = false
  create_content_safety_account = false
  create_storage_account        = false
  create_cognitive_account      = true

  existing_cognitive_account_name = local.document_intelligence_name
  cognitive_account_kind          = "FormRecognizer"
  cognitive_account_sku           = var.document_intelligence_sku

  cognitive_account_local_auth_enabled = false
  public_network_access_cognitive      = false
}

resource "azurerm_private_endpoint" "document_intelligence" {
  provider            = azurerm.aks
  name                = "${local.document_intelligence_name}-pe"
  resource_group_name = "cft-${var.env}-network-rg"
  location            = var.location
  subnet_id           = data.azurerm_subnet.private_endpoints.id
  tags                = var.common_tags

  private_service_connection {
    name                           = "${local.document_intelligence_name}-psc"
    is_manual_connection           = false
    private_connection_resource_id = module.document_intelligence.cognitive_account_id
    subresource_names              = ["account"]
  }

  private_dns_zone_group {
    name                 = "endpoint-dnszonegroup"
    private_dns_zone_ids = local.cognitive_private_dns_zone_ids
  }
}

resource "azurerm_private_endpoint" "document_intelligence_preview" {
  count               = var.env == "aat" ? 1 : 0
  provider            = azurerm.aks_preview
  name                = "${local.document_intelligence_name}-preview-pe"
  resource_group_name = "cft-preview-network-rg"
  location            = var.location
  subnet_id           = data.azurerm_subnet.preview_private_endpoints[0].id
  tags                = var.common_tags

  private_service_connection {
    name                           = "${local.document_intelligence_name}-preview-psc"
    is_manual_connection           = false
    private_connection_resource_id = module.document_intelligence.cognitive_account_id
    subresource_names              = ["account"]
  }

  private_dns_zone_group {
    name                 = "endpoint-dnszonegroup"
    private_dns_zone_ids = local.cognitive_private_dns_zone_ids
  }
}

resource "azurerm_role_assignment" "document_intelligence_user" {
  scope                = module.document_intelligence.cognitive_account_id
  role_definition_name = "Cognitive Services User"
  principal_id         = data.azurerm_user_assigned_identity.pcs.principal_id
}
