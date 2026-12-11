## Context

Voir `proposal.md` (Why, carte des parcours) pour la motivation.

**Tunnel d'inscription et points d'entrée sans SMS**

```
 Phase1  nom / tel  --> createUser()  --> SMS envoyé      [SignUpTest : erreurs uniquement]
    |
 Phase2  code SMS   --> login(tel, code)                  [hors périmètre : code réel requis]
    |
 ============ compte créé + connecté ============
    |
 Phase3  goal       --> updateUserGoal()        <--- HomeFragment : goal vide/NONE
    |                                                 (FRAGMENT_NUMBER = 3)
    v
 OnboardingZoneChoiceActivity --> updateAddress() <--- HomeFragment : aucune adresse valide
    |   (Asso -> AssociationChoice, Partner, EditPhoto)
    v
 EnhancedOnboarding --> updateUserInterests()   <--- HomeFragment : prefs "enhanced" absentes
   (intérêts, catégories, disponibilités, félicitations)
```

**Faits établis dans le code**
- `OnboardingStartActivity.FRAGMENT_NUMBER` est un `var` statique public : le positionner à `3` avant le lancement ouvre directement la Phase 3.
- `OnboardingZoneChoiceActivity.newIntent(context, UserType)` permet un lancement direct avec le type d'utilisateur.
- `HomeFragment.runHomeEntryGatingIfNeeded()` déclenche les redirections à partir de l'utilisateur **rechargé depuis le serveur** (`userPresenter.getUser`) et de préférences locales :
  - `PREF_GATING_ZONE_SHOWN` (garde-fou goal/zone, **à usage unique** : passe à `true` au premier déclenchement) ;
  - `PREF_GATING_ENHANCED_ONBOARDING_SHOWN` et `PREF_ENHANCED_ONBOARDING_COMPLETED` (onboarding enrichi).
- `User.USER_GOAL_NONE = ""`.
- `OnboardingAPI.updateAddress` ne permet pas de vider une adresse.
- Les écrans modifient l'état serveur du compte : `goal` (Phase 3), adresse (zone), `interests` / `concerns` / `involvements` / disponibilités (onboarding enrichi).
- `OnboardingZoneChoiceActivity` utilise Google Places Autocomplete (réseau Google, suggestions affichées dans une popup).
- `EntourageTestAfterLogin` (base des tests `afterLogin/`) connecte le compte `BuildConfig.TEST_ACCOUNT_LOGIN` / `TEST_ACCOUNT_PWD` (variables d'environnement) via `OnboardingAPI.syncLogin`, gère `Intents`, et expose déjà `forceOnboarding(done)` qui écrit `PREF_GATING_ENHANCED_ONBOARDING_SHOWN` et `PREF_ENHANCED_ONBOARDING_COMPLETED`.
- `e2e/E2ECredentials` relaie les mêmes `BuildConfig.TEST_ACCOUNT_LOGIN` / `TEST_ACCOUNT_PWD` : les scénarios `e2e/` et les tests `afterLogin/` partagent **un seul compte de test**. Toute modification non restaurée par un test d'onboarding affecte donc aussi les scénarios e2e.
- `afterLogin/enhanced_onboarding/EnhancedOnboardingTest.kt` existe : il vérifie seulement les deux premières étapes (présentation, souhaits).
  - **Depuis le rebase sur develop (2026-12-11)** : develop a déplacé et réécrit ce test en `e2e/EnhancedOnboardingScenarioTest.kt` (parcours complet, retour arrière, mode association, écrans de fin), complété par `e2e/EnhancedOnboardingEndScreenMatrixTest.kt`. L'extension faite par ce change (tâche 3.3) a été abandonnée au rebase, car elle est couverte par ces scénarios.
  - Les redirections de l'accueil (`runHomeEntryGatingIfNeeded`) vivent désormais aussi dans `HomeComposeFragment`, avec les mêmes préférences.

## Goals / Non-Goals

**Goals:**
- Tester les écrans post-SMS sans recevoir de SMS, avec le compte de test existant (`TEST_ACCOUNT_LOGIN`).
- Tester au moins une redirection automatique de l'accueil vers l'onboarding.
- Laisser le compte dans son état d'origine après chaque scénario, même en cas d'échec.

**Non-Goals:**
- Aucune modification du code de production (sauf ajout ponctuel d'un `testTag` ou d'un id, discuté au cas par cas).
- Pas d'infrastructure de backend simulé.

## Decisions

### D1. Lancement direct des écrans (option 1) avant les redirections (option 2)
Les scénarios lancent directement `OnboardingStartActivity` (avec `FRAGMENT_NUMBER = 3`), `OnboardingZoneChoiceActivity` et `EnhancedOnboarding` via `ActivityScenario`, sur un compte déjà connecté.
- **Pourquoi** : déterministe, indépendant de l'état serveur du compte, et couvre la quasi-totalité des écrans à 0 %.
- **Alternative écartée en premier** : passer uniquement par l'accueil (option 2). Cela dépend d'un état serveur précis et d'un garde-fou à usage unique, donc c'est plus fragile. On l'ajoute ensuite pour tester la redirection elle-même.

### D2. Redirections : 2a obligatoire, 2b conditionnelle, 2c abandonnée
- **2a. Onboarding enrichi** : `forceOnboarding(done = false)` (déjà présent dans `EntourageTestAfterLogin`) puis on lance `MainActivity`, et on vérifie l'arrivée sur `EnhancedOnboarding`. Seules des préférences locales sont touchées, donc aucun risque serveur.
- **2b. Goal manquant** : on met le `goal` à `""` via `updateUserGoal`, on efface `PREF_GATING_ZONE_SHOWN`, puis on lance `MainActivity` et on vérifie l'arrivée en Phase 3. **Conditionnée** à ce que le backend accepte un goal vide. Sinon, le scénario est ignoré via `Assume` et la limite est documentée.
  - **Résultat (tâche 4.2, 2026-09-29)** : le backend preprod **accepte** `goal = ""` via `PATCH users/me` et le relit vide. Le scénario 2b s'exécute donc réellement ; l'`Assume` reste en garde-fou si ce comportement change.
- **2c. Zone manquante** : abandonnée, car l'API ne peut pas vider une adresse. L'écran de zone est couvert par D1.

### D0. Emplacement : `afterLogin/`, pas `e2e/`
Tous les scénarios de ce lot démarrent avec un compte connecté : ils vont dans `afterLogin/` et étendent `EntourageTestAfterLogin`.
- Écrans de `onboarding/onboard` (Phase 3, zone, association/partenaire) et redirections depuis l'accueil → nouveau package `afterLogin/onboarding/`, qui reprend la convention existante (un sous-package par package de `main`, comme `afterLogin/enhanced_onboarding/`).
- Onboarding enrichi → **extension de** `afterLogin/enhanced_onboarding/EnhancedOnboardingTest.kt` plutôt qu'une nouvelle classe. *Caduc depuis le rebase : ce test est devenu `e2e/EnhancedOnboardingScenarioTest.kt` sur develop, qui couvre le parcours complet.*
- Le helper d'instantané/restauration vit dans `afterLogin/onboarding/` (ou dans `EntourageTestAfterLogin` s'il sert à d'autres suites).
- `beforeLogin/` accueillerait un futur test de la Phase 2 si un code SMS fixe existe côté preprod (voir Open Questions).
- **Alternative écartée** : `e2e/`, réservé aux scénarios de bout en bout multi-écrans (`ConnexionScenarioTest`, `CreationEvenementScenarioTest`…).

### D3. Compte de test existant, avec instantané et restauration
Les tests utilisent le compte de test existant (`TEST_ACCOUNT_LOGIN`, celui de `EntourageTestAfterLogin`), **sans jamais modifier son mot de passe**. Dans le `@Before`, on lit l'utilisateur depuis le serveur et on garde un instantané (goal, adresse principale, intérêts, préoccupations, engagements, disponibilités). Dans le `@After`, on restaure cet instantané par l'API, puis on remet les préférences locales du garde-fou à leur état initial.
- **Pourquoi** : c'est le choix validé avec l'équipe, et il évite de gérer un second compte.
- **Alternative écartée** : un compte staging dédié à l'onboarding. Il serait plus isolé, mais ce n'est pas jugé nécessaire.
- La restauration passe par un helper partagé entre les scénarios d'onboarding, pour ne pas dupliquer la logique.

### D4. Choix de la zone : saisie d'une adresse connue et sélection dans la popup
La zone est choisie en tapant une adresse stable (par exemple une grande ville), en attendant les suggestions de Places, puis en sélectionnant la première via un `RootMatcher` de popup.
- **Alternative** : utiliser la géolocalisation, si l'écran le propose. Elle dépend des permissions et de la position de l'appareil, donc elle est moins reproductible.

### D5. Mesure avant/après
La baseline est la coverage filtrée actuelle (32,9 %). Après le lot, on relance `createEntourageDebugCoverageReport` puis `entourageDebugCoverageReport`, et on compare les fichiers `onboarding/onboard/*` et `enhanced_onboarding/*`. Le chiffre sert au suivi, ce n'est pas un critère de réussite.

### D6. Correction de `OnboardingZoneChoiceActivity` (hors périmètre initial)
Le scénario de zone n'affichait aléatoirement aucune suggestion. Des logs temporaires ont montré que Places répondait bien (5 suggestions pour « Strasbourg ») et que l'écran appelait `showDropDown`, mais que l'adapter était ensuite vide. Cause : l'`AutoCompleteTextView` lance son propre filtrage de l'`ArrayAdapter` en tâche de fond à chaque frappe. Quand la saisie va plus vite que Places, un filtrage lancé sur la liste encore vide peut se terminer après le remplissage de l'adapter et remplacer les suggestions par un résultat vide ; la liste se ferme et rien ne la rouvre. Le bug touche aussi les utilisateurs (frappe rapide ou réseau lent).
- **Correction** : `PlacesSuggestionsAdapter`, un `ArrayAdapter` dont le filtre laisse la liste intacte (les suggestions sont déjà filtrées côté Places) et renvoie le nombre d'éléments pour que la liste reste ouverte.
- **Alternative écartée** : relancer le filtre après chaque réponse, ce qui réduit la course sans la supprimer.
- **Vérification** : avant, le scénario était ignoré 3 fois sur 4 dans le package ; après, 4 passages sur 4 réussis, avec la liste ouverte dès le premier relevé.

## Risks / Trade-offs

- **[Places Autocomplete lent ou indisponible]** → attente explicite des suggestions avec un délai généreux (30 s : la première requête après installation a dépassé 15 s lors de l'implémentation). Si aucune suggestion n'arrive, on ignore le scénario via `Assume` plutôt que de le faire échouer.
- **[Restauration ratée : compte laissé sans goal ou avec une autre adresse, ce qui fausse les autres scénarios]** → restauration dans un `@After` exécuté même en cas d'échec, avec vérification (relecture de l'utilisateur) et log explicite si la restauration échoue.
- **[Garde-fou à usage unique (`PREF_GATING_ZONE_SHOWN`)]** → remis à zéro dans chaque `setUp` qui teste une redirection, et remis à `true` à la fin pour ne pas déclencher de redirection dans les autres suites.
- **[Clés de préférences privées (`PREF_GATING_ZONE_SHOWN` est `private`)]** → on utilise la valeur littérale côté test. Si la clé est renommée, le test cassera, ce qui est acceptable et visible.
- **[`FRAGMENT_NUMBER` statique non remis à 0]** → le remettre à `0` dans le `@After` pour ne pas perturber `SignUpTest` et `PreOnboardingTest`.
- **[Backend refusant un goal vide (2b)]** → scénario ignoré via `Assume`, et la limite est notée dans ce document.
- **[Choix du profil « Association » en Phase 3, qui mène vers AssociationChoice/Partner et peut créer un rattachement réel]** → les branches Association/Partner ne sont couvertes que si l'effet serveur peut être annulé. Sinon, on s'arrête à l'affichage de l'écran.
  - **Décision (tâche 3.4)** : affichage seulement. Valider `OnboardingAssociationChoiceActivity` ou `PartnerOnboardingActivity` appelle `partners/join` (demande de rattachement) ou `createPartner`/`createAssociation` (nouvelle association sur le staging), et l'app n'expose aucun appel pour annuler une demande en attente ou supprimer une association créée. `OnboardingAssociationTest` vérifie donc l'affichage et le chargement de la liste des associations (lecture seule), sans jamais valider.
- **[`updateUserGoal` envoie aussi `newsletter_subscription`]** → la Phase 3 transmet `hasConsent` (`false` par défaut), qui met l'abonnement newsletter du compte de test à `false`. Ce champ n'est pas exposé par le modèle `User`, il ne peut donc pas être capturé ni restauré par l'instantané. L'effet est jugé acceptable pour un compte de test.
- **[Préférences et drapeaux statiques supplémentaires découverts à l'implémentation]** → l'instantané couvre aussi `PREF_GATING_NOTIF_SHOWN` (le garde-fou des notifications passe avant celui de l'onboarding enrichi) et `EnhancedOnboarding.PREF_IS_ASSOCIATION_FROM_SUMMARY`. `EnhancedOnboarding.isAssociationFromSummary` et les drapeaux `isFromSettings*` sont remis à zéro.

## Open Questions

- Le backend preprod dispose-t-il d'un code SMS fixe pour les numéros de test ? Si oui, un lot ultérieur pourra couvrir la Phase 2 sans backend simulé.
- Dans quel ordre traiter les parcours suivants (participer à un événement, signaler) ? Ce sera décidé pour le lot 2.

## Annexe : baseline de coverage (tâche 1.2)

Mesurée le 2026-09-29 vers 11:35 sur le Pixel 7a (Android 17), `entourageDebug`, avant l'ajout des scénarios d'onboarding (seul `OnboardingAccountSnapshotTest`, qui ne fait que des appels API, était déjà présent). Suite complète : 103 tests, 1 échec sans rapport avec ce change (`MainActivityTest.testSimpleStartActivity` : une fenêtre de type dialogue masque l'accueil).

Total filtré : **lignes 34,0 %** (13 648 / 40 175), **branches 19,8 %** (3 616 / 18 238). La hausse par rapport aux 32,9 % de la proposition vient des tests de pré-onboarding ajoutés entre-temps (commit `0cda1fdd5`).

| Fichier | Lignes couvertes | Taux |
|---|---|---|
| **`onboarding/onboard/`** | 406/1879 | 22 % |
| `AssociationViewModel.kt` | 0/104 | 0 % |
| `OnboardingAssociationChoiceActivity.kt` | 0/133 | 0 % |
| `OnboardingEditPhotoFragment.kt` | 0/110 | 0 % |
| `OnboardingEnumClassInterface.kt` | 4/83 | 5 % |
| `OnboardingPhase1Fragment.kt` | 263/360 | 73 % |
| `OnboardingPhase2Fragment.kt` | 0/228 | 0 % |
| `OnboardingPhase3Fragment.kt` | 0/70 | 0 % |
| `OnboardingStartActivity.kt` | 139/306 | 45 % |
| `OnboardingZoneChoiceActivity.kt` | 0/256 | 0 % |
| `PartnerOnboardingActivity.kt` | 0/164 | 0 % |
| `ProfileChoiceAdapter.kt` | 0/34 | 0 % |
| **`enhanced_onboarding/`** | 95/295 | 32 % |
| `EnhancedOnboarding.kt` | 63/143 | 44 % |
| `OnboardingNavigation.kt` | 0/29 | 0 % |
| `OnboardingViewModel.kt` | 26/116 | 22 % |
| **`enhanced_onboarding/fragments/`** | 119/719 | 17 % |
| `EnhancedOnboardingAssoFragment.kt` | 0/105 | 0 % |
| `OnboardingActionWishesFragment.kt` | 71/132 | 54 % |
| `OnboardingCategorieFragment.kt` | 0/76 | 0 % |
| `OnboardingCongratsFragment.kt` | 0/107 | 0 % |
| `OnboardingDisponibilityFragment.kt` | 0/72 | 0 % |
| `OnboardingInterestFragment.kt` | 0/140 | 0 % |
| `OnboardingInterestsAdapter.kt` | 31/62 | 50 % |
| `OnboardingPresentationFragment.kt` | 17/25 | 68 % |

## Annexe : coverage après le lot (tâche 5.2)

Mesurée le 2026-09-29 sur le Pixel 7a (Android 17), `entourageDebug`, suite complète : **110 tests, 110 réussis**.

Total filtré : **lignes 34,0 % → 36,7 %** (14 745 / 40 131), **branches 19,8 % → 21,4 %** (3 896 / 18 188).

| Package / fichier | Avant | Après |
|---|---|---|
| **`onboarding/onboard/`** | 22 % | **49 %** |
| `OnboardingPhase3Fragment.kt` | 0 % | 100 % |
| `ProfileChoiceAdapter.kt` | 0 % | 100 % |
| `OnboardingZoneChoiceActivity.kt` | 0 % | 79 % |
| `OnboardingStartActivity.kt` | 45 % | 60 % |
| `OnboardingAssociationChoiceActivity.kt` | 0 % | 50 % (affichage seul, cf. D2/3.4) |
| `PartnerOnboardingActivity.kt` | 0 % | 38 % (affichage seul) |
| `AssociationViewModel.kt` | 0 % | 24 % |
| `OnboardingPhase2Fragment.kt` | 0 % | 0 % (hors périmètre : code SMS) |
| `OnboardingEditPhotoFragment.kt` | 0 % | 0 % |
| **`enhanced_onboarding/`** | 32 % | **64 %** |
| `OnboardingViewModel.kt` | 22 % | 72 % |
| `EnhancedOnboarding.kt` | 44 % | 66 % |
| **`enhanced_onboarding/fragments/`** | 17 % | **62 %** |
| `OnboardingInterestFragment.kt` | 0 % | 91 % |
| `OnboardingCategorieFragment.kt` | 0 % | 88 % |
| `OnboardingDisponibilityFragment.kt` | 0 % | 82 % |
| `OnboardingCongratsFragment.kt` | 0 % | 56 % |
| `EnhancedOnboardingAssoFragment.kt` | 0 % | 0 % (mode association non parcouru) |

Restent non couverts : la Phase 2 (code SMS), l'édition de photo et la branche « association » de l'onboarding enrichi.

> Ces chiffres ont été mesurés **avant le rebase sur develop**. Les gains sur `enhanced_onboarding/` venaient de l'extension de `afterLogin/enhanced_onboarding/EnhancedOnboardingTest.kt`, abandonnée au rebase ; ils sont désormais portés par `e2e/EnhancedOnboardingScenarioTest.kt` (develop). La coverage n'a pas été remesurée après le rebase.

## Annexe : vérification après le rebase sur develop (2026-12-11)

Branche rebasée sur develop (`fb3759b4d`), Pixel 7a (Android 17), `entourageDebug`. Une erreur de résolution de conflit dans `CommentComposeItems.kt` (imports de develop supprimés) a été corrigée avant les runs.

| Suite | Passages | Résultat |
|---|---|---|
| `afterLogin/onboarding/` (7 tests) | 3 | 3 × 7/7 |
| `e2e/EnhancedOnboardingScenarioTest` (6 tests) | 3 | 3 × 6/6 |
| `beforeLogin/PreOnboardingTest` (6 tests) | 1 | 6/6 |
| `MainActivityTest`, `SignUpTest`, `ConnexionScenarioTest`, `CreationEvenementScenarioTest` | 1 | 11/11 |

Aucun test ignoré : le backend preprod accepte toujours `goal = ""` (scénario 2b) et les suggestions Places sont arrivées à chaque passage.
