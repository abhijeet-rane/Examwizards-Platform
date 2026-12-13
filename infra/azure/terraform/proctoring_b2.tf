locals {
  enable_proctoring                 = local.enable && lower(tostring(var.enable_proctoring_ai)) == "true"
  proctor_storage_name_raw          = replace(lower(var.project_name), "/[^a-z0-9]/", "")
  proctor_storage_account_name      = substr("${local.proctor_storage_name_raw != "" ? local.proctor_storage_name_raw : "examwizards"}evstore", 0, 24)
  effective_proctor_internal_secret = var.proctor_internal_secret != "" ? var.proctor_internal_secret : try(random_password.proctor_internal_secret[0].result, "")
  effective_proctor_cors            = var.frontend_url != "" ? "${trimsuffix(var.frontend_url, "/")},http://localhost:5173,http://localhost:3000" : "http://localhost:5173,http://localhost:3000"
}

resource "random_password" "proctor_internal_secret" {
  count   = local.enable_proctoring && var.proctor_internal_secret == "" ? 1 : 0
  length  = 40
  special = false
}

# Dedicated Azure Storage Account for Proctoring High-Risk Snapshots (30-day retention lifecycle)
resource "azurerm_storage_account" "proctoring_evidence" {
  count                    = local.enable_proctoring ? 1 : 0
  name                     = local.proctor_storage_account_name
  resource_group_name      = azurerm_resource_group.preview[0].name
  location                 = azurerm_resource_group.preview[0].location
  account_tier             = "Standard"
  account_replication_type = "LRS"
  min_tls_version          = "TLS1_2"

  tags = {
    project = var.project_name
    purpose = "ai-proctoring-evidence"
  }
}

resource "azurerm_storage_container" "proctoring_evidence" {
  count                 = local.enable_proctoring ? 1 : 0
  name                  = "proctoring-evidence"
  storage_account_name  = azurerm_storage_account.proctoring_evidence[0].name
  container_access_type = "private"
}

resource "azurerm_storage_management_policy" "proctoring_retention" {
  count              = local.enable_proctoring ? 1 : 0
  storage_account_id = azurerm_storage_account.proctoring_evidence[0].id

  rule {
    name    = "expire-evidence-30d"
    enabled = true
    filters {
      prefix_match = ["proctoring-evidence/"]
      blob_types   = ["blockBlob"]
    }
    actions {
      base_blob {
        delete_after_days_since_modification_greater_than = 30
      }
    }
  }
}

# Dedicated Basic B2 App Service Plan (2 vCPU, 3.5 GiB RAM) isolated from B1 API+Chatbot
resource "azurerm_service_plan" "proctoring_b2" {
  count               = local.enable_proctoring ? 1 : 0
  name                = "${var.project_name}-proctor-b2-plan"
  resource_group_name = azurerm_resource_group.preview[0].name
  location            = azurerm_resource_group.preview[0].location
  os_type             = "Linux"
  sku_name            = var.proctoring_ai_sku

  tags = {
    project = var.project_name
    purpose = "ai-proctoring-engine"
  }
}

resource "azurerm_linux_web_app" "proctoring_ai" {
  count               = local.enable_proctoring ? 1 : 0
  name                = "${var.project_name}-proctoring-ai"
  resource_group_name = azurerm_resource_group.preview[0].name
  location            = azurerm_service_plan.proctoring_b2[0].location
  service_plan_id     = azurerm_service_plan.proctoring_b2[0].id
  https_only          = true

  site_config {
    always_on          = true
    websockets_enabled = true
    health_check_path  = "/health"
    app_command_line   = "sh startup.sh"

    application_stack {
      python_version = "3.11"
    }
  }

  app_settings = merge(
    {
      "SCM_DO_BUILD_DURING_DEPLOYMENT"         = "true"
      "PRE_BUILD_COMMAND"                      = "pip install --no-cache-dir torch torchvision --index-url https://download.pytorch.org/whl/cpu"
      "PORT"                                   = "8090"
      "WEBSITES_PORT"                          = "8090"
      "PROCTOR_INTERNAL_SECRET"                = local.effective_proctor_internal_secret
      "SPRING_INTERNAL_EVENT_URL"              = "https://${var.project_name}-api.azurewebsites.net/api/proctoring/internal/events"
      "SPRING_INTERNAL_EMBEDDING_URL_TEMPLATE" = "https://${var.project_name}-api.azurewebsites.net/api/proctoring/internal/sessions/{session_uid}/embedding"
      "PUBLIC_BASE_URL"                        = "https://${var.project_name}-proctoring-ai.azurewebsites.net"
      "AZURE_STORAGE_CONNECTION_STRING"        = azurerm_storage_account.proctoring_evidence[0].primary_connection_string
      "AZURE_STORAGE_CONTAINER"                = azurerm_storage_container.proctoring_evidence[0].name
      "CORS_ALLOWED_ORIGINS"                   = local.effective_proctor_cors
      "OMP_NUM_THREADS"                        = "2"
      "MKL_NUM_THREADS"                        = "2"
      "ORT_INTRA_OP_NUM_THREADS"               = "2"
      "MALLOC_ARENA_MAX"                       = "2"
    },
    var.jwt_secret != "" ? {
      "JWT_SECRET" = var.jwt_secret
    } : {}
  )

  tags = {
    project = var.project_name
    purpose = "ai-proctoring-engine"
  }
}
