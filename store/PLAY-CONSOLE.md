# Publier MovePulse sur Google Play – checklist et réponses aux formulaires

Ce fichier regroupe ce que Google demande dans la Play Console, avec les réponses déjà prêtes. Les points marqués ⚠️ sont à vérifier ou à faire avant d'envoyer. Les règles de Google évoluent : relisez chaque écran de la console avant de valider.

## 0. À faire avant tout (code et compte)

| # | À faire | État |
|---|---|---|
| 1 | **Compte développeur** Google Play (frais uniques de 25 $, vérification d'identité). ⚠️ Pour un compte *personnel* créé récemment, Google exige un **test fermé : 12 testeurs minimum pendant 14 jours consécutifs** avant de pouvoir demander l'accès à la production. Prévoir ce délai. | à faire |
| 2 | **targetSdk** : l'appli cible l'API 34. ⚠️ Google impose un niveau récent aux nouvelles applis (35 depuis août 2025, probablement 36 depuis août 2026). À relever (`targetSdk` et `compileSdk` dans `app/build.gradle.kts`) puis retester, avant de publier. | à faire |
| 3 | **Signature de release** : créer une clé d'upload (`keytool`), la **sauvegarder hors du dépôt**, activer *Play App Signing* dans la console. Ne jamais committer le keystore. | à faire |
| 4 | **Bundle** : publier un `.aab` (`./gradlew bundleRelease`), pas un APK. | à faire |
| 5 | **Version** : `versionCode` à incrémenter à chaque envoi (actuellement 1), `versionName` 0.1.0 → plutôt 1.0.0 pour la première publication. | à décider |
| 6 | **R8/minification** : `isMinifyEnabled = false` aujourd'hui. Facultatif (APK plus gros, pas de blocage). | facultatif |
| 7 | **Politique de confidentialité** : `PRIVACY.md`, URL à saisir : `https://github.com/bulrog/move-pulse/blob/main/PRIVACY.md` (dépôt public). ⚠️ Remplacer `<CONTACT EMAIL>` / `<EMAIL DE CONTACT>` par une adresse réelle avant de publier. | à compléter |
| 8 | **Licence** du dépôt : aucune pour l'instant. Si le code est public, choisir une licence (MIT, GPL…) ; sinon « tous droits réservés » par défaut. | à décider |

## 1. Fiche de l'application (Présence sur le Play Store → Fiche principale)

- Textes : `store/listing-en.md` (langue par défaut) et `store/listing-fr.md` (ajouter le français comme traduction).
- **Icône 512×512** : `store/assets/icon-512.png` (extraite de l'icône de l'app ; Google arrondit les coins lui-même).
- **Image de présentation 1024×500** : `store/assets/feature-graphic.png` (obligatoire). Faite rapidement : à remplacer si vous avez mieux.
- **Captures d'écran téléphone** (2 minimum, 8 maximum) : `store/screenshots/` (reprises du README : liste du jour, trajet, stats, modes, réglages). Format accepté (côté mini 320 px, rapport ≤ 2:1), mais **basse définition (400×789)**. ⚠️ Recommandation : refaire 4 à 6 captures en pleine résolution sur le téléphone (1080×2340 dépasse le rapport 2:1, donc rogner à 1080×2160). ⚠️ Elles contiennent vos vrais trajets et commentaires : vérifiez qu'elles ne montrent rien de privé.
- Captures tablette 7" / 10" : facultatif (l'appli est utilisable en tablette, sinon ignorer).
- Catégorie : *Cartes et navigation* (ou *Style de vie*). Coordonnées : e-mail obligatoire, site web facultatif (dépôt GitHub).

## 2. Contenu de l'application (Politique → Contenu de l'application)

| Question | Réponse |
|---|---|
| Politique de confidentialité | URL ci-dessus |
| Annonces | **Non**, l'appli ne contient pas de publicité |
| Accès à l'appli | Toutes les fonctions sont accessibles sans compte ni identifiants : « aucune restriction » |
| Public cible | **18 ans et plus** (ou 13+) ; ne pas cibler les enfants → pas de règles « Familles » |
| Application d'actualités / de santé / financière / gouvernementale | **Non** pour tout |
| Identifiant publicitaire | **Non** utilisé |
| Questionnaire de classification (IARC) | Catégorie *Utilitaire / Productivité*. Réponses : pas de violence, contenu sexuel, langage grossier, drogue, jeu d'argent, pas d'achats, **pas de partage de position avec d'autres utilisateurs**, pas de contenu généré par les utilisateurs partagé. Résultat attendu : tout public |
| Fonctionnalités financières / cryptomonnaies | Aucune |

## 3. Sécurité des données (Data safety)

Rappel : Google appelle « collectée » une donnée **transmise hors de l'appareil**. MovePulse ne transmet rien (aucune permission `INTERNET`, aucun SDK d'analyse). Vérifiez la définition dans l'aide de la console au moment de remplir.

| Question | Réponse |
|---|---|
| L'appli collecte-t-elle ou partage-t-elle des types de données requis ? | **Non** (les données restent sur l'appareil ; l'export est déclenché par l'utilisateur vers l'appli de son choix) |
| Les données sont-elles chiffrées en transit ? | Sans objet (aucune transmission) |
| Les utilisateurs peuvent-ils demander la suppression ? | Les données sont locales : la désinstallation supprime tout (et *Réinitialiser ce jour* supprime un jour). La console peut demander une URL de suppression : renvoyer vers la section « Conservation et suppression » de la politique |

Si la console exigeait malgré tout de déclarer la position (par prudence ou si vous préférez la transparence maximale) : **Position précise et approximative**, *traitée uniquement sur l'appareil*, non partagée, finalité *Fonctionnalité de l'appli*, collecte facultative (l'utilisateur active l'enregistrement).

## 4. Permissions sensibles (Politique → Contenu de l'application)

L'appli **n'utilise pas** `ACCESS_BACKGROUND_LOCATION` : le formulaire « localisation en arrière-plan » ne s'applique donc pas. Elle utilise un **service de premier plan de type location**, à déclarer :

**Déclaration « Autorisations de service de premier plan » (type : Location)**
- Fonction : *enregistrement des trajets de l'utilisateur*.
- Texte à saisir : « L'utilisateur active explicitement l'enregistrement dans les Réglages. Un service au premier plan avec notification permanente enregistre les points GPS pour détecter et mesurer ses trajets (distance, durée, mode de transport). L'arrêt de la notification ou la désactivation du réglage arrête l'enregistrement. La fonction est impossible si le service s'interrompt (trajets en cours de journée, écran éteint). »
- ⚠️ Google demande souvent une **courte vidéo** (30 s environ) : activer l'enregistrement dans les Réglages, montrer la notification, faire quelques pas, ouvrir la vue du jour avec le trajet.

| Permission | Pourquoi (à justifier si demandé) |
|---|---|
| `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` | Enregistrer les trajets |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION` | Service d'enregistrement visible |
| `POST_NOTIFICATIONS` | Notification d'enregistrement et rappel quotidien |
| `RECEIVE_BOOT_COMPLETED` | Réarmer le rappel quotidien après un redémarrage |

Pas d'alarme exacte, pas d'accès aux fichiers (l'export passe par le menu de partage), pas de `QUERY_ALL_PACKAGES`.

⚠️ **Texte d'information à l'écran avant la permission** : Google exige un avis clair avant de demander la position. L'appli demande actuellement la permission à l'activation de l'enregistrement, sans écran d'explication préalable. Il est conseillé d'ajouter une courte boîte de dialogue (« MovePulse utilise votre position pour enregistrer vos trajets ; elle reste sur le téléphone ») avant la demande système. Je peux le faire dans le code.

## 5. Publication

1. Créer l'application dans la console (langue par défaut : anglais, application gratuite, déclarations de conformité).
2. **Test interne** pour valider le `.aab` (jusqu'à 100 testeurs, sans délai).
3. **Test fermé** : 12 testeurs, 14 jours (compte personnel récent) → bouton *Demander l'accès à la production*.
4. **Production** : choisir les pays, soumettre la version. L'examen prend de quelques heures à plusieurs jours.
5. Pays : si vous voulez limiter (par exemple France, Belgique), le faire dans *Pays/régions*.
6. Prix : gratuit ; ⚠️ une appli gratuite ne peut plus devenir payante ensuite.

## 6. Fichiers de ce dossier

- `assets/icon-512.png`, `assets/feature-graphic.png`
- `screenshots/` : captures reprises du README
- `listing-en.md`, `listing-fr.md` : textes de la fiche
- `../PRIVACY.md` : politique de confidentialité (EN + FR)
