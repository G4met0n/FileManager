package com.meatproxy.filemanager.data.mounts

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Discovers nearby SMB/NAS, SFTP, and FTP servers on the local Wi-Fi network via Android mDNS (NsdManager).
 */
object LanNasScanner {

    private val SERVICE_TYPES = listOf(
        "_smb._tcp." to MountType.SMB,
        "_sftp-ssh._tcp." to MountType.SFTP,
        "_ftp._tcp." to MountType.FTP
    )

    fun discoverNearbyHosts(context: Context): Flow<List<DiscoveredLanHost>> = callbackFlow {
        val nsd = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
        if (nsd == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val found = LinkedHashMap<String, DiscoveredLanHost>()
        val listeners = mutableListOf<NsdManager.DiscoveryListener>()

        for ((serviceType, mountType) in SERVICE_TYPES) {
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) {}
                override fun onServiceFound(service: NsdServiceInfo) {
                    runCatching {
                        @Suppress("DEPRECATION")
                        nsd.resolveService(service, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                            override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                                @Suppress("DEPRECATION")
                                val ip = serviceInfo.host?.hostAddress ?: return
                                val port = serviceInfo.port.takeIf { it > 0 } ?: mountType.defaultPort
                                val key = "${mountType.name}:$ip:$port"
                                synchronized(found) {
                                    found[key] = DiscoveredLanHost(
                                        name = serviceInfo.serviceName.ifBlank { ip },
                                        host = ip,
                                        port = port,
                                        suggestedType = mountType
                                    )
                                    trySend(found.values.toList())
                                }
                            }
                        })
                    }
                }
                override fun onServiceLost(service: NsdServiceInfo) {}
                override fun onDiscoveryStopped(serviceType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    runCatching { nsd.stopServiceDiscovery(this) }
                }
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                    runCatching { nsd.stopServiceDiscovery(this) }
                }
            }
            runCatching {
                nsd.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
                listeners += listener
            }
        }

        awaitClose {
            for (l in listeners) {
                runCatching { nsd.stopServiceDiscovery(l) }
            }
        }
    }
}
