SUMMARY = "softmic-daemon PoC"
DESCRIPTION = "Stream raw Voice input audio to local application containers"
LICENSE = "CLOSED"

SRC_URI = "${CMF_GITHUB_ROOT}/feature-test-tools;${CMF_GITHUB_SRC_URI_SUFFIX} \
		   file://softmic-openssl.cnf \
		   "
SRCREV = "5e351419f7f63980fd9bd3bf0d77c6f473aadb18"
PV = "0.1.0"
PR = "r0"

S = "${WORKDIR}/git/softmic-daemon"

inherit cmake pkgconfig systemd useradd

USERADD_PACKAGES = "${PN}"
GROUPADD_PARAM:${PN} = "--system softmic"
USERADD_PARAM:${PN} = "--system --home-dir /nonexistent --no-create-home --shell /sbin/nologin --gid softmic softmic"
SYSTEMD_SERVICE:${PN} = "softmic-daemon.service"

DEPENDS += "openssl openssl-native libwebsockets wpeframework"
RDEPENDS:${PN} += "openssl libwebsockets wpeframework ca-certificates"
PACKAGE_WRITE_DEPS += "openssl-native debianutils-native"

EXTRA_OECMAKE += "-DCMAKE_BUILD_TYPE=Release -DSOFTMIC_BUILD_TEST_APP=ON"

SOFTMIC_GENERATE_CERTIFICATE ?= "1"

do_install:append() {
	softmic_dir="${D}${sysconfdir}/softmic"
	softmic_cert="$softmic_dir/server.crt"
	softmic_key="$softmic_dir/server.key"
	install -d -m 0750 "$softmic_dir"
	chown 0:softmic "$softmic_dir"

	if [ -e "${WORKDIR}/server.crt" ] || [ -e "${WORKDIR}/server.key" ]; then
		[ -f "${WORKDIR}/server.crt" ] && [ -f "${WORKDIR}/server.key" ] ||
			bbfatal "softmic requires both server.crt and server.key in SRC_URI"
		install -m 0644 "${WORKDIR}/server.crt" "$softmic_cert"
		install -m 0640 "${WORKDIR}/server.key" "$softmic_key"
	elif [ -e "$softmic_cert" ] || [ -e "$softmic_key" ]; then
		[ -f "$softmic_cert" ] && [ -f "$softmic_key" ] ||
			bbfatal "softmic requires both server.crt and server.key; refusing to replace partial credentials"
	else
		[ "${SOFTMIC_GENERATE_CERTIFICATE}" = "1" ] ||
			bbfatal "Supply softmic server.crt and server.key or enable SOFTMIC_GENERATE_CERTIFICATE"
		bbwarn "Generating a development softmic TLS identity shared by all devices using this package"
		(
			umask 077
			openssl req -config "${WORKDIR}/softmic-openssl.cnf" \
				-x509 -newkey rsa:2048 -sha256 -nodes -days 3650 \
				-keyout "$softmic_key" -out "$softmic_cert" \
				-subj "/CN=localhost" \
				-addext "subjectAltName=DNS:localhost,IP:127.0.0.1,IP:::1" \
				-addext "basicConstraints=critical,CA:FALSE" \
				-addext "keyUsage=critical,digitalSignature,keyEncipherment" \
				-addext "extendedKeyUsage=serverAuth"
		) || bbfatal "Failed to generate the softmic TLS identity"
	fi

	openssl x509 -in "$softmic_cert" -noout -checkend 0 ||
		bbfatal "The softmic certificate is invalid or expired"
	softmic_cert_pubkey=$(openssl x509 -in "$softmic_cert" -pubkey -noout) ||
		bbfatal "Cannot read the softmic certificate public key"
	softmic_key_pubkey=$(openssl pkey -in "$softmic_key" -passin pass: -pubout) ||
		bbfatal "The softmic private key must be valid and unencrypted"
	[ "$softmic_cert_pubkey" = "$softmic_key_pubkey" ] ||
		bbfatal "The softmic certificate and private key do not match"

	chown 0:softmic "$softmic_cert" "$softmic_key" "$softmic_dir/softmic.json"
	chmod 0644 "$softmic_cert"
	chmod 0640 "$softmic_key" "$softmic_dir/softmic.json"

	install -d -m 0755 "${D}${prefix}/local/share/ca-certificates"
	install -m 0644 "$softmic_cert" \
		"${D}${prefix}/local/share/ca-certificates/softmic-local.crt"
	chown 0:0 "${D}${prefix}/local/share/ca-certificates/softmic-local.crt"
}

pkg_postinst:${PN}() {
	SYSROOT="$D" "$D${sbindir}/update-ca-certificates"
}

pkg_postrm:${PN}() {
	if [ -x "$D${sbindir}/update-ca-certificates" ]; then
		SYSROOT="$D" "$D${sbindir}/update-ca-certificates"
	fi
}

FILES:${PN} += " /etc/* /lib/systemd/ ${prefix}/local/share/ca-certificates/softmic-local.crt"
