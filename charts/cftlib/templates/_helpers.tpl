{{- define "cftlib.name" -}}
{{- .Release.Name | lower | trunc 63 | trimSuffix "-" -}}
{{- end -}}

{{- define "cftlib.selectorLabels" -}}
app.kubernetes.io/name: {{ include "cftlib.name" . }}
app.kubernetes.io/instance: {{ .Release.Name }}
{{- end -}}

{{- define "cftlib.labels" -}}
{{ include "cftlib.selectorLabels" . }}
helm.sh/chart: {{ printf "%s-%s" .Chart.Name .Chart.Version | replace "+" "_" | trunc 63 | trimSuffix "-" }}
app.kubernetes.io/managed-by: {{ .Release.Service }}
{{- end -}}

{{- define "cftlib.serviceAccountName" -}}
{{- default .Release.Namespace .Values.serviceAccountName -}}
{{- end -}}

{{/* Renders "true" when the feature is in the features list. Takes (dict "root" $ "feature" "hmc"). */}}
{{- define "cftlib.hasFeature" -}}
{{- if has .feature (.root.Values.features | default list) }}true{{ end -}}
{{- end -}}

{{/* Renders "true" when the Service Bus emulator and its SQL Server run in the pod. */}}
{{- define "cftlib.serviceBusEnabled" -}}
{{- if kindIs "bool" .Values.serviceBus.enabled -}}
{{- if .Values.serviceBus.enabled }}true{{ end -}}
{{- else if or (include "cftlib.hasFeature" (dict "root" . "feature" "hmc")) (include "cftlib.hasFeature" (dict "root" . "feature" "servicebus")) -}}
true
{{- end -}}
{{- end -}}

{{- define "cftlib.vaultsEnabled" -}}
{{- $global := .Values.global | default dict -}}
{{- if or (not (hasKey $global "enableKeyVaults")) $global.enableKeyVaults }}true{{ end -}}
{{- end -}}

{{/* The URL stubbed variables point at. */}}
{{- define "cftlib.stubbedUrl" -}}
{{- if and .Values.stubbed (not .Values.stubbedUrl) (not .Values.wiremock.enabled) -}}
{{- fail "stubbed needs wiremock.enabled or stubbedUrl" -}}
{{- end -}}
{{- if .Values.stubbedUrl -}}
{{- tpl .Values.stubbedUrl . -}}
{{- else -}}
{{- printf "http://%s" (tpl .Values.wiremock.releaseNameOverride .) -}}
{{- end -}}
{{- end -}}

{{/* Name of a vault as the java chart derives it. Takes (dict "root" $ "vault" "my-team" "info" {...}). */}}
{{- define "cftlib.vaultName" -}}
{{- $env := (.root.Values.global | default dict).environment -}}
{{- if or (default false .info.excludeEnvironmentSuffix) (not $env) -}}
{{- .vault -}}
{{- else -}}
{{- printf "%s-%s" .vault $env -}}
{{- end -}}
{{- end -}}

{{/*
A SecretProviderClass reading secrets from one vault. Takes
(dict "root" $ "name" "<spc name>" "keyvault" "<vault name>" "secrets" [...] "syncSecret" "<k8s secret name or empty>").
Secrets are names, or maps of name and alias. With syncSecret, each is also written into that Kubernetes Secret
under its alias once a pod mounts the volume.
*/}}
{{- define "cftlib.secretProviderClass" -}}
{{- $root := .root -}}
{{- $global := $root.Values.global | default dict -}}
{{- $serviceAccount := lookup "v1" "ServiceAccount" $root.Release.Namespace (include "cftlib.serviceAccountName" $root) -}}
apiVersion: secrets-store.csi.x-k8s.io/v1
kind: SecretProviderClass
metadata:
  name: {{ .name }}
  labels:
    {{- include "cftlib.labels" $root | nindent 4 }}
spec:
  provider: azure
  parameters:
    userAssignedIdentityID: ""
    {{- if $root.Values.workloadIdentityClientId }}
    clientID: {{ $root.Values.workloadIdentityClientId | quote }}
    {{- else if and $serviceAccount $serviceAccount.metadata $serviceAccount.metadata.annotations (hasKey $serviceAccount.metadata.annotations "azure.workload.identity/client-id") }}
    clientID: {{ index $serviceAccount.metadata.annotations "azure.workload.identity/client-id" | quote }}
    {{- else if not (lookup "v1" "Namespace" "" $root.Release.Namespace) }}
    clientID: "00000000-0000-0000-0000-000000000000"
    {{- else }}
    {{- fail (printf "no workload identity client id for service account %q: set workloadIdentityClientId, or annotate the service account with azure.workload.identity/client-id" (include "cftlib.serviceAccountName" $root)) }}
    {{- end }}
    keyvaultName: {{ .keyvault | quote }}
    tenantId: {{ required "global.tenantId is required" $global.tenantId | quote }}
    objects: |
      array:
      {{- range .secrets }}
      {{- $secret := ternary . (dict "name" .) (kindIs "map" .) }}
        - |
          objectName: {{ $secret.name | replace "<ENV>" ($global.environment | default "") }}
          objectType: secret
          {{- if $secret.alias }}
          objectAlias: {{ $secret.alias }}
          {{- end }}
          {{- if $secret.version }}
          objectVersion: {{ $secret.version }}
          {{- end }}
      {{- end }}
  {{- if .syncSecret }}
  secretObjects:
    - secretName: {{ .syncSecret }}
      type: Opaque
      data:
        {{- range .secrets }}
        {{- $secret := ternary . (dict "name" .) (kindIs "map" .) }}
        - objectName: {{ default $secret.name $secret.alias }}
          key: {{ default $secret.name $secret.alias }}
        {{- end }}
  {{- end }}
{{- end -}}

{{/* The platform key vaults that apply, as a list of dicts with key and info. */}}
{{- define "cftlib.platformVaults" -}}
{{- $active := list -}}
{{- if and (include "cftlib.vaultsEnabled" .) (eq (lower .Values.authMode) "aat") -}}
{{- range $key, $info := .Values.platformKeyVaults -}}
{{- if and $info (not $info.disabled) (include "cftlib.hasFeature" (dict "root" $ "feature" $info.feature)) -}}
{{- $active = append $active (dict "key" $key "info" $info) -}}
{{- end -}}
{{- end -}}
{{- end -}}
{{- toJson $active -}}
{{- end -}}

{{/* Renders "true" when the aat-env secret is mounted. */}}
{{- define "cftlib.aatEnvEnabled" -}}
{{- if and (include "cftlib.vaultsEnabled" .) .Values.aatEnv.enabled (eq (lower .Values.authMode) "aat") }}true{{ end -}}
{{- end -}}
