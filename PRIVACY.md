# MovePulse – Privacy policy / Politique de confidentialité

*Last updated / Dernière mise à jour : 30 December 2026*

[English](#english) · [Français](#français)

---

## English

MovePulse is a personal app that records your trips with the phone's GPS, splits them into segments by transport mode, and estimates distance and CO₂. This policy explains what the app does with your data.

### In short

- **Everything stays on your phone.** The app has **no server, no account, no advertising and no analytics**. It does not even request the `INTERNET` permission, so it cannot send anything over the network.
- **The developer receives no data** about you or your trips.
- You can export or delete your data at any time.

### Data the app processes

| Data | Why | Where it is stored |
|---|---|---|
| **Precise and approximate location** (GPS points with time, accuracy and speed) | Detect trips, compute distances, speeds and the transport mode | Local database on your phone only |
| **Trips you validate or edit** (times, mode, passengers, distance, optional comment) | Build your daily view and statistics | Local database on your phone only |
| **Your settings** (language, daily reminder time, custom transport modes and emission factors) | Personalise the app | Local storage on your phone only |

The app does not read your contacts, photos, microphone, camera, messages or advertising ID.

### Location

Location is used only to record your trips. Recording runs in a **foreground service** that shows a permanent notification while it is active. It starts only after you switch **Record trips (GPS)** on in Settings, and you can switch it off at any time. Location is obtained through the Android system location services (Google Play services *Fused Location Provider*); the app itself does not send it anywhere. The app does not use the "background location" permission.

After a phone reboot the app only re-arms the daily reminder; it does not restart the recording by itself.

### Notifications

The app can show (1) the recording notification and (2) a daily reminder to validate your day, at the time you choose. You can refuse the notification permission; the app still works.

### Sharing and export

The app shares nothing by itself. If you use **Export data** (JSON or CSV), the file is created on your phone and you choose where to send it with the Android share sheet. From that moment, the file is under your control and the policy of the app you chose applies. **Import** only reads a file you select.

### Retention and deletion

- Data is kept on your phone until you delete it.
- **Reset this day** removes the trips, GPS points and validation of that day.
- **Uninstalling the app deletes all its data.** Android automatic backup is disabled for this app, so no copy is stored in your Google account by the app.
- Because the developer holds no data, there is nothing to delete on a server.

### Children

The app is not directed to children and does not knowingly collect their data.

### Third parties

The only third-party component that touches location is the Android/Google Play services location API, which is part of your phone's operating system and is governed by Google's own privacy policy. The app contains no advertising or analytics library.

### Changes

If this policy changes, the new version is published at the same address with a new date.

### Contact

Questions: open an issue at https://github.com/bulrog/move-pulse/issues or write to **<CONTACT EMAIL>**.

---

## Français

MovePulse est une application personnelle qui enregistre vos trajets avec le GPS du téléphone, les découpe en segments par mode de transport et estime la distance et le CO₂. Cette politique explique ce que l'application fait de vos données.

### En bref

- **Tout reste sur votre téléphone.** L'application n'a **ni serveur, ni compte, ni publicité, ni outil d'analyse**. Elle ne demande même pas la permission `INTERNET` : elle ne peut rien envoyer par le réseau.
- **Le développeur ne reçoit aucune donnée** vous concernant ni concernant vos trajets.
- Vous pouvez exporter ou supprimer vos données à tout moment.

### Données traitées

| Donnée | Pourquoi | Où elle est stockée |
|---|---|---|
| **Position précise et approximative** (points GPS avec heure, précision et vitesse) | Détecter les trajets, calculer distances, vitesses et mode de transport | Base de données locale, sur votre téléphone uniquement |
| **Trajets validés ou modifiés** (heures, mode, passagers, distance, commentaire facultatif) | Construire la vue du jour et les statistiques | Base de données locale, sur votre téléphone uniquement |
| **Vos réglages** (langue, heure du rappel, modes de transport personnalisés et facteurs d'émission) | Personnaliser l'application | Stockage local, sur votre téléphone uniquement |

L'application ne lit ni vos contacts, ni vos photos, ni le micro, ni la caméra, ni vos messages, ni l'identifiant publicitaire.

### Localisation

La position sert uniquement à enregistrer vos trajets. L'enregistrement s'exécute dans un **service au premier plan** qui affiche une notification permanente tant qu'il est actif. Il ne démarre qu'après que vous avez activé **Enregistrer les trajets (GPS)** dans les Réglages, et vous pouvez le désactiver à tout moment. La position est obtenue via les services de localisation d'Android (*Fused Location Provider* de Google Play services) ; l'application elle-même ne l'envoie nulle part. Elle n'utilise pas la permission de « localisation en arrière-plan ».

Après un redémarrage du téléphone, l'application ne réarme que le rappel quotidien ; elle ne relance pas l'enregistrement d'elle-même.

### Notifications

L'application peut afficher (1) la notification d'enregistrement et (2) un rappel quotidien pour valider votre journée, à l'heure que vous choisissez. Vous pouvez refuser la permission de notification ; l'application fonctionne quand même.

### Partage et export

L'application ne partage rien d'elle-même. Si vous utilisez **Exporter les données** (JSON ou CSV), le fichier est créé sur votre téléphone et vous choisissez où l'envoyer avec le menu de partage d'Android. Il est ensuite sous votre contrôle et la politique de l'application choisie s'applique. **Importer** lit seulement un fichier que vous sélectionnez.

### Conservation et suppression

- Les données restent sur votre téléphone jusqu'à ce que vous les supprimiez.
- **Réinitialiser ce jour** supprime les trajets, les points GPS et la validation de ce jour.
- **Désinstaller l'application supprime toutes ses données.** La sauvegarde automatique d'Android est désactivée pour cette application : aucune copie n'est envoyée sur votre compte Google par l'application.
- Le développeur ne détenant aucune donnée, il n'y a rien à supprimer sur un serveur.

### Enfants

L'application ne s'adresse pas aux enfants et ne collecte pas sciemment leurs données.

### Tiers

Le seul composant tiers qui touche à la position est l'API de localisation d'Android / Google Play services, qui fait partie du système de votre téléphone et relève de la politique de confidentialité de Google. L'application ne contient aucune bibliothèque de publicité ou d'analyse.

### Modifications

En cas de changement, la nouvelle version est publiée à la même adresse avec une nouvelle date.

### Contact

Questions : ouvrez un ticket sur https://github.com/bulrog/move-pulse/issues ou écrivez à **<EMAIL DE CONTACT>**.
