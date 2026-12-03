# Azure Cosmos DB Client Library for Java

# Benchmarking Tool

## Build the benchmarking tool

```bash
git clone https://github.com/Azure/azure-sdk-for-java.git
cd azure-sdk-for-java
cd sdk/cosmos/
mvn clean package -f pom.xml -DskipTests -Dgpg.skip -Ppackage-assembly
```

and then the package will be generated.

## Run the WriteThroughput workload

```bash
java -jar azure-cosmos-benchmark/target/azure-cosmos-benchmark-4.0.1-beta.1-jar-with-dependencies.jar \
 -serviceEndpoint $endpoint -masterKey $masterkey \
 -databaseId $dbname -collectionId $colname \
 -consistencyLevel Eventual -concurrency 10 -numberOfOperations 1000000 \
 -operation WriteThroughput -connectionMode Direct
```

## Managed identity authentication

Set `isManagedIdentityRequired` to `true` and select a user-assigned managed identity with its
`aadManagedIdentityClientId` in the workload JSON:

```json
{
  "orchestrator": {
    "tenants": [
      {
        "id": "managed-identity-large-token",
        "serviceEndpoint": "https://<account>.documents.azure.com:443/",
        "databaseId": "benchdb",
        "containerId": "benchcoll",
        "operation": "ReadThroughput",
        "isManagedIdentityRequired": true,
        "aadManagedIdentityClientId": "<user-assigned-managed-identity-client-id>"
      }
    ]
  }
}
```

Pass the JSON file to the benchmark with `-workloadConfig <path-to-json>`. Attach the selected identity
to the Azure host running the benchmark, grant it the required Cosmos DB data-plane permissions,
and pre-create the database and container.

If the client ID is omitted, the existing `COSMOS.AAD_MANAGED_IDENTITY_ID` system property or
`COSMOS_AAD_MANAGED_IDENTITY_ID` environment variable is used, in that order. With no client ID
configured, the credential uses the host's system-assigned managed identity.

**Behavior change:** `isManagedIdentityRequired` now uses `ManagedIdentityCredential` rather than
`DefaultAzureCredential`. It does not fall back to environment credentials, Azure CLI credentials,
or a developer login. The legacy `aadTenantId` and `aadLoginEndpoint` settings (and their system
property/environment equivalents) do not configure managed identity authentication. The master-key
path is unchanged when `isManagedIdentityRequired` is `false`.

When a credential returns an access token, the benchmark logs `tokenBytes` and
`authorizationHeaderValueBytes` at INFO level, tagged with the tenant `id`. These measure the
UTF-8 token and the URL-encoded Cosmos authorization value, respectively; they exclude HTTP/RNTBD
framing and HTTP/2 compression. Tokens and authorization values are never logged by this measurement.
Measurement happens on token acquisition/refresh, not on every item request, and adds no configuration
flags or token cache.

To compare sizes, provision identities with different group memberships outside the benchmark,
then select each identity's client ID for otherwise identical runs. Compare the measured byte counts,
not just group counts: claim emission, group overage, and managed identity token caching affect the
issued size. Membership changes can take hours to appear; see
[managed identity authorization limitations](https://learn.microsoft.com/entra/identity/managed-identities-azure-resources/managed-identity-best-practice-recommendations#limitation-of-using-managed-identities-for-authorization).

## Sample Report:

```
2/13/19 9:32:39 PM =============================================================

-- Meters ----------------------------------------------------------------------
#Successful Operations
             count = 89934
         mean rate = 1798.56 events/second
     1-minute rate = 1718.45 events/second
     5-minute rate = 1630.17 events/second
    15-minute rate = 1610.01 events/second
#Unsuccessful Operations
             count = 0
         mean rate = 0.00 events/second
     1-minute rate = 0.00 events/second
     5-minute rate = 0.00 events/second
    15-minute rate = 0.00 events/second

-- Timers ----------------------------------------------------------------------
Latency
             count = 89938
         mean rate = 1798.64 calls/second
     1-minute rate = 1718.65 calls/second
     5-minute rate = 1630.37 calls/second
    15-minute rate = 1610.21 calls/second
               min = 3.97 milliseconds
               max = 22.81 milliseconds
              mean = 5.37 milliseconds
            stddev = 0.96 milliseconds
            median = 5.26 milliseconds
              75% <= 5.70 milliseconds
              95% <= 6.40 milliseconds
              98% <= 6.93 milliseconds
              99% <= 7.51 milliseconds
            99.9% <= 17.37 milliseconds
```

## Other Currently Supported Workloads

* ReadThroughput,
* WriteThroughput,
* QueryInClauseParallel
* ReadMyWrites


You can provide ``--help`` to the tool to see the list of other work loads (read, etc) and other options.


