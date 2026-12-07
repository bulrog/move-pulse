# MovePulse

Application personnelle **Android** de suivi de déplacements, de découpage de journée et d'estimation de kilomètres et d'émissions de CO₂.

Pensée comme un outil personnel sobre, local-first et fidèle à la réalité de la journée (dans l'esprit d'un suivi personnel sans gamification, sans points ni compte obligatoire).

---

## 1. Objectif et philosophie

- **Usage personnel et local-first** : les données de localisation, de segments, de préréglages et de validation sont stockées localement sur le téléphone (base Room / SQLite).
- **Validation de fin de journée** : l'application rassemble les déplacements de la journée et propose une **vue consolidée à valider**, plutôt que d'interrompre l'utilisateur pendant ses trajets.
- **Contrôle humain sur le découpage** : l'auto-découpage propose une première segmentation avec distance, durée et vitesse moyenne, et l'utilisateur peut **ajuster les frontières entre segments avec des sliders**.
- **Rattrapage manuel simple** : en cas de trou de géolocalisation ou d'oubli, l'utilisateur peut ajouter un segment manuellement avec heure de début, heure de fin, préréglage et distance.
- **Préréglages et paramètres fins** : chaque segment est rattaché à un préréglage (*Ma voiture*, *Voiture de quelqu'un*, *TGV*, *Train diesel*, *Vélo*, *Marche*, *Avion*) avec des paramètres contextuels comme le **nombre de passagers**.

---

## 2. Parcours utilisateur principal

1. **Collecte des déplacements dans la journée**
   - L'application collecte des points horodatés (et éventuellement des signaux de mouvement Android) lorsqu'un déplacement se produit.
2. **Affichage de la journée et auto-découpage**
   - L'utilisateur ouvre la vue d'une journée (aujourd'hui ou un jour précédent).
   - L'application affiche les **segments** détectés sur la journée avec : plage horaire, distance (km), durée et **vitesse moyenne (km/h)**.
3. **Ajustement des segments via des sliders**
   - L'utilisateur peut déplacer les bornes entre segments adjacents à l'aide de **sliders** (et scinder ou fusionner un segment si besoin).
   - La distance, la durée et la vitesse moyenne des segments impactés se recalculent en temps réel.
4. **Ajout manuel d'un segment (rattrapage / trou GPS)**
   - L'utilisateur peut créer un nouveau segment manuellement en saisissant :
     - **Heure de début** et **heure de fin** (avec contrôle de cohérence `début < fin` et gestion des chevauchements avec les segments existants).
     - **Préréglage** dès la création (*Ma voiture*, *Voiture de quelqu'un*, *TGV*, *Train diesel*, *Vélo*, *Marche*, *Avion*) et ses paramètres associés (ex. *nombre de passagers*).
     - **Distance en km** : calculée si des points GPS exploitables existent sur la plage, ou **saisie manuelle** (avec possibilité d'une estimation rapide via la durée et la vitesse moyenne typique du préréglage choisi) quand il manque des données GPS.
5. **Attribution du préréglage et des paramètres**
   - Pour chaque segment (automatique ou manuel), l'utilisateur vérifie ou choisit le **préréglage** et renseigne les paramètres contextuels (par exemple le **nombre de passagers**, `1` par défaut, pour *Ma voiture* ou *Voiture de quelqu'un*).
6. **Validation, kilomètres et calcul de CO₂**
   - Une fois la journée validée, l'application calcule les kilomètres et les émissions de CO₂ par segment, par préréglage et sur la journée complète.
7. **Notification automatique de rappel de fin de journée**
   - Une notification locale programmée (à une heure configurable, par défaut par exemple **20h30**) rappelle à l'utilisateur de vérifier et valider ses déplacements du jour.
   - Cliquer sur la notification ouvre directement la vue de la journée à valider.
8. **Historique et synthèse**
   - Consultation des totaux (km et CO₂) par jour, semaine ou mois, et répartition par préréglage.

---

## 3. Préréglages et règles de calcul CO₂

Les facteurs d'émission ci-dessous servent de base configurable afin de refléter au mieux l'usage réel de l'utilisateur.

| Préréglage | Paramètre contextuel | Logique de calcul indicative |
| :--- | :--- | :--- |
| **Ma voiture** | Nombre de passagers (`>= 1`) | `(distance_km * facteur_vehicule_g_par_km) / nb_passagers` |
| **Voiture de quelqu'un** | Nombre de passagers (`>= 1`) | `(distance_km * facteur_voiture_tiers_g_par_km) / nb_passagers` |
| **TGV** | Optionnel (ex. passagers = `1`) | `distance_km * facteur_tgv_g_par_km` |
| **Train diesel** | Optionnel (ex. passagers = `1`) | `distance_km * facteur_train_diesel_g_par_km` |
| **Vélo** | Aucun | `0 g CO₂` (`distance_km` comptabilisé) |
| **Marche** | Aucun | `0 g CO₂` (`distance_km` comptabilisé) |
| **Avion** | Optionnel | `distance_km * facteur_avion_g_par_km` |

> Note : la convention des facteurs d'émission (émission **par véhicule** divisée par le nombre de passagers vs émission **par passager**) doit être explicite dans le modèle de données et dans l'interface de configuration.

---

## 4. Architecture et stack technique envisagée

- **Plateforme** : Android uniquement (développement dans **Android Studio**).
- **Langage et UI** : Kotlin + **Jetpack Compose** (à partir d'une *Empty Activity*).
- **Persistance locale** : **Room** (SQLite) pour les points, segments, préréglages, journées validées et réglages.
- **Localisation et activité** : *Fused Location Provider* et/ou *Activity Recognition*, avec gestion des permissions runtime et des optimisations batterie Android.
- **Rappels planifiés** : planification locale (ex. *WorkManager* / *AlarmManager*) avec canal de notification dédié et gestion de la permission `POST_NOTIFICATIONS` (Android 13+).

---

## 5. Plan d'action étape par étape

1. **Étape 1 — Cadrage et modèle de données**
   - Créer les entités Room (`DayRecord`, `LocationPoint`, `TripSegment`, `TransportPreset`, `AppSettings`), la logique de calcul distance / vitesse / CO₂ et les préréglages par défaut.
2. **Étape 2 — Écran de journée avec données simulées (mock), sliders et ajout manuel**
   - Construire la vue de la journée en Compose avec segments, vitesse moyenne, *sliders* d'ajustement des bornes et formulaire d'ajout manuel d'un segment (heure début/fin, préréglage, distance).
3. **Étape 3 — Sélecteur de préréglages, passagers et validation de journée**
   - Finaliser le choix du préréglage par segment, le champ *nombre de passagers* conditionnel, la validation d'une journée et l'affichage des totaux km et CO₂.
4. **Étape 4 — Collecte réelle sur Android et notification quotidienne**
   - Brancher la collecte de localisation/activité, gérer les permissions Android, et ajouter la notification automatique de fin de journée (heure configurable + ouverture directe sur le jour).
5. **Étape 5 — Synthèse, édition des préréglages et export**
   - Ajouter l'historique et les synthèses (km et CO₂), l'édition des préréglages/facteurs CO₂ et l'export des données (JSON / CSV).