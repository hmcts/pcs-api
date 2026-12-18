provider "azurerm" {
  features {}
  alias           = "postgres_network"
  subscription_id = var.aks_subscription_id
}

data "azurerm_key_vault" "pcs_key_vault" {
  name                = "pcs-${var.env}"
  resource_group_name = "pcs-${var.env}"
}

module "postgresql" {
  providers = {
    azurerm.postgres_network = azurerm.postgres_network
  }

  source        = "git@github.com:hmcts/terraform-module-postgresql-flexible?ref=master"
  env           = var.env
  product       = var.product
  component     = var.component
  name          = var.product
  business_area = "cft"

  subnet_suffix = "expanded"
  common_tags   = var.common_tags
  pgsql_databases = concat([
    {
      name : var.product
      schemas_for_reader_access : ["public", "draft", "ccd"]
      schemas_for_writer_access : ["public", "draft", "ccd"]
    }
    ], var.env == "aat" ? [
    # The AAT staging release (case type PCS-staging) keeps its cases and background jobs apart from AAT's
    {
      name : "${var.product}_staging"
      schemas_for_reader_access : ["public", "draft", "ccd"]
      schemas_for_writer_access : ["public", "draft", "ccd"]
    }
  ] : [])
  pgsql_server_configuration = [
    {
      name  = "backslash_quote"
      value = "on"
    },
    {
      name  = "pg_qs.query_capture_mode"
      value = "top"
    }
  ]

  pgsql_version        = var.pgsql_version
  admin_user_object_id = var.jenkins_AAD_objectId

  # Setup access for JiT DB reader group (DTS JIT Access pcs DB Reader SC)
  # and JiT DB writer group (DTS JIT Access pcs DB Writer SC).
  enable_write_group_access      = true
  force_user_permissions_trigger = "2"

}

# FlexibleServer v14 creds
resource "azurerm_key_vault_secret" "POSTGRES-USER" {
  name         = "${var.component}-POSTGRES-USER"
  value        = module.postgresql.username
  key_vault_id = data.azurerm_key_vault.pcs_key_vault.id
}

resource "azurerm_key_vault_secret" "POSTGRES-PASS" {
  name         = "${var.component}-POSTGRES-PASS"
  value        = module.postgresql.password
  key_vault_id = data.azurerm_key_vault.pcs_key_vault.id
}

resource "azurerm_key_vault_secret" "POSTGRES_HOST" {
  name         = "${var.component}-POSTGRES-HOST"
  value        = module.postgresql.fqdn
  key_vault_id = data.azurerm_key_vault.pcs_key_vault.id
}

resource "azurerm_key_vault_secret" "POSTGRES_DATABASE" {
  name         = "${var.component}-POSTGRES-DATABASE"
  value        = var.product
  key_vault_id = data.azurerm_key_vault.pcs_key_vault.id
}

resource "azurerm_key_vault_secret" "POSTGRES_PORT" {
  name         = "${var.component}-POSTGRES-PORT"
  value        = "5432"
  key_vault_id = data.azurerm_key_vault.pcs_key_vault.id
}
