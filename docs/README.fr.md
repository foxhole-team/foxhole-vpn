<h1 align="center">FoxHole VPN</h1>

<div align="center">

FoxHole VPN est un client VPN simple pour Android 7 et versions ultérieures. Importez un profil de votre fournisseur VPN ou de votre serveur et connectez-vous depuis votre téléphone. La gestion des routeurs OpenWrt associés est disponible en bêta publique.

</div>

<p align="center">
    <img
      src="../media/fhg.gif"
      alt="FoxHole VPN"
      width="180"
      height="180"
    >
</p>

<div align="center">

[🇬🇧 English](../README.md) · [🇷🇺 Русский](README.ru.md) · [🇩🇪 Deutsch](README.de.md) · [🇫🇷 **Français**](README.fr.md) · [🇪🇸 Español](README.es.md) · [🇯🇵 日本語](README.ja.md) · [🇨🇳 简体中文](README.zh-CN.md) · [🇸🇦 العربية](README.ar.md)

</div>

<p align="center">
  <a href="https://github.com/foxhole-team/foxhole-vpn/releases">
    <img src="https://img.shields.io/github/v/release/foxhole-team/foxhole-vpn?label=version&style=flat-square" alt="GitHub Version">
  </a>
  <img src="https://img.shields.io/badge/status-stable-success?style=flat-square" alt="Status: stable">
  <a href="https://f-droid.org/packages/com.foxhole.vpn/">
    <img src="https://img.shields.io/f-droid/v/com.foxhole.vpn?label=F-Droid&logo=f-droid&style=flat-square" alt="F-Droid Version">
  </a>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.foxhole.vpn%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Ffoxhole-team%2Ffoxhole-vpn%22%2C%22author%22%3A%22FoxHole%20Team%22%2C%22name%22%3A%22FoxHole%20VPN%22%2C%22preferredApkIndex%22%3A0%2C%22additionalSettings%22%3A%22%7B%5C%22apkFilterRegEx%5C%22%3A%5C%22arm64-v8a%5B.%5Dapk%24%5C%22%2C%5C%22invertAPKFilter%5C%22%3Afalse%2C%5C%22verifyLatestTag%5C%22%3Atrue%7D%22%2C%22overrideSource%22%3A%22GitHub%22%7D" title="Obtainium · ARM64">
    <img src="https://img.shields.io/badge/Obtainium-add%20app-1A73E8?style=flat-square" alt="Get it on Obtainium · ARM64">
  </a>
</p>

<a id="ecosystem"></a>
<a id="-écosystème-foxhole"></a>

<div align="center">

**FoxHole ecosystem**

[FoxHole Guard](https://github.com/foxhole-team/foxhole-guard) · [**FoxHole VPN**](https://github.com/foxhole-team/foxhole-vpn) · [FoxHole Core](https://github.com/foxhole-team/foxhole-core) · [FoxHole OpenWRT](https://github.com/foxhole-team/foxhole-openwrt-client) · [FoxHole DB](https://github.com/foxhole-team/foxhole-db)

<details>
<summary>Rôles des projets</summary>

| Projet | Rôle |
| --- | --- |
| [FoxHole Guard](https://github.com/foxhole-team/foxhole-guard) | Android : VPN, Tor/I2P, règles de trafic et surveillance locale |
| [**FoxHole VPN**](https://github.com/foxhole-team/foxhole-vpn) | Android : client VPN simple et gestion OpenWrt appairée |
| [FoxHole Core](https://github.com/foxhole-team/foxhole-core) | Cœur réseau Rust commun ; fonctions selon la compilation |
| [FoxHole OpenWrt](https://github.com/foxhole-team/foxhole-openwrt-client) | VPN de routeur et gestion du réseau local |
| [FoxHole DB](https://github.com/foxhole-team/foxhole-db) | Règles signées et données de référence |

</details>

</div>




Nous développons et maintenons FoxHole VPN avec notre propre temps et nos propres ressources, en utilisant des outils d’IA. Votre soutien nous aide à consacrer plus de temps au projet. [Soutenir le développement →](#cryptocurrency-wallets)

Prend en charge VLESS, VMess, Trojan, Shadowsocks/Outline, WireGuard, AmneziaWG (expérimental), Hysteria2, Naive, TUIC et AnyTLS. Importe les configurations FoxHole Guard compatibles, les liens et abonnements v2rayTun, le YAML Clash/mihomo, le JSON SIP008 et les clés dynamiques Outline (`ssconf://`). Partagez uniquement avec des personnes de confiance : les profils exportés et leurs liens sources peuvent contenir des identifiants.

L’import transfère les paramètres de connexion pris en charge. Les règles et autres réglages clients de Clash/mihomo ne sont pas transférés ; les `proxy-providers` externes ne sont pas pris en charge. La compatibilité avec les profils Guard concerne la connexion VPN, sans transfert de Tor, I2P, du pare-feu ni des scénarios Guard.

<p align="center"><a href="#quickstart">Démarrer</a> · <a href="#features">Fonctions</a> · <a href="#details">Détails</a> · <a href="#whats-new">Nouveautés</a></p>

<a id="whats-new"></a>

> **🆕 Nouveautés - 1.1.0**
>
> - Ajout de nouveaux thèmes pour l’application.
> - L’écran de gestion du routeur dispose d’une nouvelle animation.
> - La tuile VPN des réglages rapides d’Android permet de connecter et de déconnecter le VPN. Les icônes des notifications et des actions ont été mises à jour.
> - Les sections Réseau domestique et Clients VPN ont été mises à jour.
> - Un modèle 3D interactif du routeur permet de consulter les ports et les radios Wi-Fi actifs, le mode VPN, les règles de contournement, la latence, le débit et la charge. Nécessite la version 1.1.0 ou ultérieure de l’API FoxHole OpenWrt.

[Continuité et limites des mises à jour de l’application](app-update-continuation.md).

<a id="quickstart"></a>

## ⬇️ Démarrage et téléchargement

Android 7 (API 24) ou ultérieur est requis. Les architectures APK disponibles sont indiquées dans la version publiée.

1. Choisissez votre architecture APK dans [GitHub Releases](https://github.com/foxhole-team/foxhole-vpn/releases).
2. Importez le profil de votre serveur ou fournisseur par fichier, presse-papiers ou QR code.
3. Connectez-vous et confirmez la demande VPN Android.

Obtainium · ARM64. Pour les autres architectures, choisissez l’APK dans [GitHub Releases](https://github.com/foxhole-team/foxhole-vpn/releases).

<table align="center">
  <tr>
    <td align="center"><a href="../media/readme/fr/00_main.png"><img src="../media/readme/fr/00_main.png" width="168" alt="FoxHole VPN"><br>FoxHole VPN</a></td>
    <td align="center"><a href="../media/readme/fr/01_scenarios.png"><img src="../media/readme/fr/01_scenarios.png" width="168" alt="Routage"><br>Routage</a></td>
    <td align="center"><a href="../media/readme/fr/02_openwrt.png"><img src="../media/readme/fr/02_openwrt.png" width="168" alt="FoxHole OpenWrt"><br>FoxHole OpenWrt</a></td>
    <td align="center"><a href="../media/readme/fr/03_settings.png"><img src="../media/readme/fr/03_settings.png" width="168" alt="Paramètres"><br>Paramètres</a></td>
  </tr>
</table>

## 🤖 Plateformes prises en charge

Android 7 (API 24) ou ultérieur est requis. Les profils de compilation peuvent inclure `arm64-v8a`, `armeabi-v7a`, `x86` et `x86_64` ; chaque version publiée indique les APK disponibles.

La politique actuelle des paquets et mises à jour du routeur admet OpenWrt 25.12.5 avec `mediatek/filogic` et `x86/64`, sous réserve d’un catalogue authentifié pour l’architecture exacte, de dépendances et d’une ABI du noyau compatibles, et d’assez de mémoire flash/RAM. Un nom de cible ne valide pas tous les modèles de routeur.

## 📦 Disponibilité des versions

Chaque version publiée indique les architectures APK et les cibles de routeur disponibles. Une option de compilation ou une recette source ne prouve ni la compatibilité avec un appareil ni la disponibilité sur F-Droid ; l’inclusion sur F-Droid reste soumise à son examen.

<a id="features"></a>

## 🎛️ Commandes au quotidien

- Importez des profils depuis le presse-papiers, un fichier ou un code QR ; partagez les profils enregistrés et actualisez ceux qui conservent une source d’abonnement.
- Choisissez un protocole parmi les options d’un profil importé. Le changement de protocole du profil actif demande confirmation avant la reconnexion.
- Les widgets de l’écran d’accueil affichent l’état de connexion et permettent de démarrer ou d’arrêter le profil sélectionné.
- Choisissez le thème et la langue dans les paramètres : anglais, russe, allemand, français, espagnol, japonais, chinois simplifié ou arabe.

Si activés dans Paramètres → Mises à jour en arrière-plan, les abonnements sont actualisés par défaut environ toutes les 12 heures et les tables signées d’empreintes TLS de FoxHole DB sont vérifiées toutes les 24 heures. Chaque vérification peut y être désactivée séparément. L’installation des données exige toujours votre action. La version GitHub recherche une mise à jour de l’application chaque jour ; le téléchargement et l’installation d’un APK exigent votre action et une confirmation Android. La version F-Droid ne recherche ni n’installe ses propres mises à jour APK : utilisez F-Droid. Android peut retarder les tâches en arrière-plan.

Ces mises à jour modifient les données utilisées par le cœur pour former TLS ClientHello. L’installation d’une mise à jour vérifiée exige votre action.

[Contrat de routage des applications](application-routing.md) · [Formats et limites des règles de sites](website-routing-formats.md) · [Routage de domaines WireGuard et DNS](wireguard-domain-dns.md).

<a id="details"></a>

## 🛜 Gestion du routeur (bêta publique)

> [!NOTE]
> La recherche locale, la configuration et tout nouvel appairage exigent le parcours Wi-Fi/LAN prévu avec le VPN arrêté. Un appairage existant peut utiliser l’option distincte de gestion via le VPN domestique, selon les conditions de confiance et de consentement ci-dessous.

La gestion du routeur est en bêta publique. La compatibilité des appareils ainsi que l’installation et les mises à jour sont encore en cours de validation.

> [!IMPORTANT]
> La disponibilité ci-dessous décrit la configuration actuelle des sources.
> Dans ce checkout, l’installation automatique par l’application reste désactivée jusqu’à la qualification du catalogue de publication. L’inspection du routeur et l’appairage avec un client compatible installé manuellement restent disponibles.
> L’association est aussi possible après l’installation manuelle de la dernière version de [FoxHole OpenWrt Client](https://github.com/foxhole-team/foxhole-openwrt-client).
> Pour l’installation et l’association, le téléphone et le routeur doivent être sur le même réseau local, et le routeur doit avoir accès à Internet.

`ACCESS_LOCAL_NETWORK` - recherche, configuration et gestion des routeurs. Sous Android 17 (API 37) ou ultérieur, si l’application cible l’API 37 ou ultérieure, elle demande l’autorisation système avant les actions LAN. Un refus bloque ces actions.

L’interrupteur de gestion concerne l’association enregistrée sélectionnée. Le désactiver arrête la gestion depuis l’application, pas le VPN du routeur ; la configuration et l’association restent disponibles pour un routeur non associé.

L’icône Wi-Fi indique uniquement une connexion Wi-Fi physique, sans SSID ni accès à la localisation. La recherche et toute nouvelle configuration/association exigent le Wi-Fi. L’adresse manuelle est préremplie une fois avec la passerelle IPv4 privée du Wi-Fi actuel, si disponible, et reste modifiable.

Gérer via le VPN domestique est un choix distinct, DÉSACTIVÉ par défaut pour chaque association existante. Il exige aussi votre confirmation Adresse IP publique (le routeur possède une IP publique et un service VPN entrant) et une route VPN active utilisable. Cette confirmation n’attribue aucune adresse et ne configure pas le pare-feu. L’application peut tenter la gestion à l’adresse privée enregistrée via ce réseau VPN avec l’identité TLS épinglée et l’authentification associée existantes ; elle n’ouvre aucun port de gestion WAN et ne permet pas de nouvelle recherche/association via le réseau mobile. Le basculement/handoff automatique du VPN du téléphone reste désactivé ; ce choix concerne uniquement la gestion du routeur.

Seuls les profils VPN entrants transmis directement à l’application par un routeur associé et authentifié reçoivent des métadonnées distinctes de liaison avec l’application. URI de connexion, configuration et formats QR restent inchangés. Les exports génériques web/QR/fournisseurs restent sans marque ; des indications importées ne créent pas de confiance à elles seules.

La reconnaissance automatique exige aussi le profil local enregistré correspondant, sa configuration actuelle et l’association sélectionnée, avec ce profil réellement connecté via le VPN de l’application. Une vérification bornée est effectuée par connexion réelle, sans minuteur, nouvelle tentative automatique ni interrogation des profils fournisseurs. Réessayer l’association est une procédure explicite Wi-Fi/autorisation/PIN : l’ancien enregistrement est conservé jusqu’à l’authentification réussie, sans accepter silencieusement une identité de certificat différente.

Avant la première installation sur le routeur, lisez et acceptez explicitement l’accord FoxHole OpenWRT Client. Ce choix est désactivé au départ et séparé des mises à jour automatiques. Aucun consentement rétroactif n’est demandé pour les routeurs déjà associés.

Installez le paquet [FoxHole OpenWrt Client](https://github.com/foxhole-team/foxhole-openwrt-client) pour gérer les profils VPN, les routes des appareils et les paquets de protocoles du routeur. La configuration nécessite OpenWrt 25.12.5 avec le gestionnaire de paquets apk et un catalogue de version authentifié pour l’architecture exacte du routeur ; elle vérifie aussi l’espace libre. Les catalogues publiés déterminent les cibles disponibles. Un accès administrateur est nécessaire. Les profils VPN de vos appareils hors du domicile nécessitent une adresse publique du routeur joignable et un VPN entrant configuré. Vérifiez l’accès depuis un réseau mobile.

Lors d’une nouvelle installation sur le routeur, la case visible des mises à jour automatiques FoxHole est initialement cochée. Décochez-la pour refuser ou modifiez la politique ensuite dans les réglages du routeur. Si elle est activée, le routeur vérifie chaque jour et installe les mises à jour vérifiées des paquets depuis les versions FoxHole, indépendamment de F-Droid. L’association d’un routeur existant conserve sa politique. Les profils et l’association sont conservés ; le micrologiciel OpenWrt et les autres paquets système ne sont pas mis à jour. Dissocier le téléphone ne désactive pas cette politique du routeur.

Les mises à jour manuelles de FoxHole depuis l’application et LuCI utilisent la même transaction authentifiée. Les installations directes par CLI/backend gardent les mises à jour automatiques désactivées par défaut.

## 🔒 Confidentialité

Les profils et réglages sont chiffrés sur l’appareil avec une clé Android Keystore. Aucun SDK publicitaire ou d’analyse. En mode de vérification ordinaire, les vérifications VPN contactent `www.google.com/generate_204` ; les données de l’IP de sortie proviennent de `ipwho.is`. Ces requêtes utilisent le réseau VPN sélectionné. Sans VPN, la position approximative peut être actualisée via la connexion Internet actuelle, y compris par un widget. Les services reçoivent la requête et son IP source. Les tables signées d’empreintes TLS proviennent de `foxhole-team.github.io/foxhole-db` ; les abonnements utilisent les URL enregistrées du fournisseur. Le GPS n’est pas nécessaire.

Exception : le mode de règles WireGuard, avec règles de sites ou applications bloquées, vérifie le résolveur DNS authentifié du profil au lieu des contrôles HTTP/IP de sortie. « Connecté » confirme ici l’accès au DNS du profil, pas à un point HTTP quelconque ou au service d’IP de sortie. La position de l’IP de sortie est indisponible et son actualisation Geo est refusée dans ce mode.


## 🤝 Contribuer

Signalez les erreurs et proposez des modifications via [Issues](https://github.com/foxhole-team/foxhole-vpn/issues).

[Distribution APK et ABI](apk-delivery-abis.md) · [Compilation F-Droid depuis les sources](fdroid-source-build.md).

## 💖 Soutenir le développement

<a id="cryptocurrency-wallets"></a>

### 🪙 Portefeuilles de cryptomonnaies

**XMR (Monero):**

```text
48yBVPTdcyJ1WoJtnKmVpEZziEsDy4HvbCW7eQDS9mfdiWPFXwZ8F5h9YZ2UTTBLxPcJgQgvth7iqLZM2yMCaQ432qaouqr
```

**BTC (Bitcoin):**

```text
bc1qatnyy7jcpqrp0d3dk9rta9vqfejgh4mysd6m2f
```

**ETH (Ethereum):**

```text
0xDEBA357Cc8f5E865ea7FFa98E138C8241A16A465
```

## 📄 Licence

[GPL-3.0-or-later](../LICENSE) · Copyright (C) 2026 FOXHOLE TEAM.

Les licences des composants figurent dans Paramètres → À propos.

[Composants tiers](../THIRD_PARTY_NOTICES.md).
