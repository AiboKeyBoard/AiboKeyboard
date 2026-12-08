@description('Azure region for all resources')
param location string = resourceGroup().location

@description('Base name used for resource naming')
param namePrefix string = 'aibokey'

@description('Container image, e.g. myacr.azurecr.io/aibokey-api:1.0.0')
param containerImage string

@description('Container listen port (AIbokey API uses 8000)')
param targetPort int = 8000

@description('Liveness probe path')
param livenessPath string = '/health/live'

@description('Readiness probe path')
param readinessPath string = '/health/ready'

@description('Custom domain hostname for the API, e.g. api.example.com')
param customDomain string = ''

@secure()
param postgresAdminPassword string

var acrName = replace('${namePrefix}acr', '-', '')
var kvName = '${namePrefix}-kv'
var pgName = '${namePrefix}-pg'
var envName = '${namePrefix}-wp'
var appName = '${namePrefix}-api'
var logName = '${namePrefix}-logs'

resource logAnalytics 'Microsoft.OperationalInsights/workspaces@2022-10-01' = {
  name: logName
  location: location
  properties: {
    sku: { name: 'PerGB2018' }
    retentionInDays: 30
  }
}

resource acr 'Microsoft.ContainerRegistry/registries@2023-07-01' = {
  name: acrName
  location: location
  sku: { name: 'Basic' }
  // Admin user required: Express environments only support token-based ACR pull
  // (username/password), not registries.identity=system.
  properties: { adminUserEnabled: true }
}

resource keyVault 'Microsoft.KeyVault/vaults@2023-07-01' = {
  name: kvName
  location: location
  properties: {
    tenantId: subscription().tenantId
    sku: { family: 'A', name: 'standard' }
    enableRbacAuthorization: true
    enableSoftDelete: true
    enablePurgeProtection: true
  }
}

resource postgres 'Microsoft.DBforPostgreSQL/flexibleServers@2023-12-01-preview' = {
  name: pgName
  location: location
  sku: { name: 'Standard_B1ms', tier: 'Burstable' }
  properties: {
    version: '16'
    administratorLogin: 'aibokey'
    administratorLoginPassword: postgresAdminPassword
    storage: { storageSizeGB: 32 }
    backup: { backupRetentionDays: 7, geoRedundantBackup: 'Disabled' }
    highAvailability: { mode: 'Disabled' }
  }
}

resource postgresDb 'Microsoft.DBforPostgreSQL/flexibleServers/databases@2023-12-01-preview' = {
  parent: postgres
  name: 'aibokey'
  properties: { charset: 'UTF8', collation: 'en_US.utf8' }
}

resource postgresRequireSsl 'Microsoft.DBforPostgreSQL/flexibleServers/configurations@2023-12-01-preview' = {
  parent: postgres
  name: 'require_secure_transport'
  properties: {
    value: 'ON'
    source: 'user-override'
  }
}

resource cae 'Microsoft.App/managedEnvironments@2024-03-01' = {
  name: envName
  location: location
  properties: {
    appLogsConfiguration: {
      destination: 'log-analytics'
      logAnalyticsConfiguration: {
        customerId: logAnalytics.properties.customerId
        sharedKey: logAnalytics.listKeys().primarySharedKey
      }
    }
  }
}

// Express environments do not support system-assigned managed identity or Key Vault
// secret refs. Use ACR admin credentials + app secrets set via az CLI after deploy.
resource containerApp 'Microsoft.App/containerApps@2024-03-01' = {
  name: appName
  location: location
  properties: {
    managedEnvironmentId: cae.id
    configuration: {
      secrets: [
        {
          name: 'acr-pwd'
          value: acr.listCredentials().passwords[0].value
        }
      ]
      ingress: {
        external: true
        targetPort: targetPort
        transport: 'http'
        allowInsecure: false
      }
      registries: [
        {
          server: acr.properties.loginServer
          username: acr.listCredentials().username
          passwordSecretRef: 'acr-pwd'
        }
      ]
    }
    template: {
      containers: [
        {
          name: 'api'
          image: containerImage
          resources: { cpu: json('0.5'), memory: '1Gi' }
          env: [
            { name: 'APP_ENV', value: 'production' }
            { name: 'TRUST_PROXY_HEADERS', value: 'true' }
            { name: 'GOOGLE_PLAY_PACKAGE_NAME', value: 'com.aibokey.keyboard' }
          ]
          probes: [
            {
              type: 'Liveness'
              httpGet: { path: livenessPath, port: targetPort }
              periodSeconds: 30
            }
            {
              type: 'Readiness'
              httpGet: { path: readinessPath, port: targetPort }
              periodSeconds: 10
            }
          ]
        }
      ]
      scale: {
        minReplicas: 1
        maxReplicas: 5
      }
    }
  }
}

output containerAppFqdn string = containerApp.properties.configuration.ingress.fqdn
output keyVaultName string = keyVault.name
output postgresFqdn string = postgres.properties.fullyQualifiedDomainName
output acrLoginServer string = acr.properties.loginServer
output managedEnvironmentName string = cae.name
output customDomainHint string = customDomain
