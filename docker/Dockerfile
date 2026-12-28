# SonarQube Community Build with the plugin installed.
# PLUGIN_URL and PLUGIN_SHA256 come from the release page of the plugin.
ARG SONARQUBE_VERSION=26.1.0.118079-community
FROM sonarqube:${SONARQUBE_VERSION}

ARG PLUGIN_URL
ARG PLUGIN_SHA256
ADD --chown=1000:0 --chmod=644 --checksum=sha256:${PLUGIN_SHA256} ${PLUGIN_URL} /opt/sonarqube/extensions/plugins/sonar-flutter-plus-plugin.jar
