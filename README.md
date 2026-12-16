# meta-image-assembler-generic
This meta layer will contain the full stack image recipes and required tools to generate them

## Softmic image provisioning

The `softmic-daemon` recipe creates a dedicated non-login `softmic` system user
and group through `useradd`, without creating a home directory, and depends on
`ca-certificates`. Existing accounts are preserved. The recipe also provisions
certificates and records file ownership and permissions during `do_install`.

To supply credentials, add `file://server.crt` and `file://server.key` to the
recipe's `SRC_URI` through a `.bbappend` and provide both files in its file search
path. A complete pair already staged in `/etc/softmic` during installation is
also preserved if no source pair is supplied. Certificates are checked for
expiry and matching public keys. The key must be unencrypted. A partial pair
fails the package build.

When neither file exists, the default `SOFTMIC_GENERATE_CERTIFICATE = "1"`
generates a self-signed non-CA development server certificate valid for 3650 days,
with SANs for `localhost`, `127.0.0.1`, and `::1`. It sets critical `CA:FALSE`
and key usage limited to digital signatures and key encipherment, without
certificate-signing authority. To require externally supplied credentials,
set the following in the distro or build configuration:

```bitbake
SOFTMIC_GENERATE_CERTIFICATE = "0"
```

The build sets these ownership and permissions:

| Path | Owner | Mode |
| --- | --- | --- |
| `/etc/softmic` | `root:softmic` | `0750` |
| `/etc/softmic/softmic.json` | `root:softmic` | `0640` |
| `/etc/softmic/server.crt` | `root:softmic` | `0644` |
| `/etc/softmic/server.key` | `root:softmic` | `0640` |

The public certificate is also installed as
`/usr/local/share/ca-certificates/softmic-local.crt` (`root:root`, `0644`). Package
post-install and post-removal scripts refresh the CA trust store, including
during image creation using native build tools. Supplied certificates
must permit TLS server authentication and cover the configured connection host.
The existing softmic systemd service continues to run as `softmic`.

Development keys generated at build time are shared by all devices using the
package, including shared-state cache reuse, and random generation is not
reproducible.

__Do not use this default for
production device identities; provision appropriate credentials instead.__
