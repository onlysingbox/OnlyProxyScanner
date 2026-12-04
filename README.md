# OnlyProxyScanner

Android app that collects public HTTP proxy endpoints from public GitHub lists and checks whether they accept an HTTPS CONNECT tunnel.

## Build
GitHub Actions builds a debug APK on every push to main and on manual dispatch. Download it from the workflow run's Artifacts section.

## Safety
Public proxies are untrusted. The app only performs a CONNECT capability check to example.com:443; it does not route personal traffic through discovered proxies. A successful check does not mean a proxy is safe, anonymous, or suitable for private data.

Sources:
- TheSpeedX/PROXY-List
- proxifly/free-proxy-list
