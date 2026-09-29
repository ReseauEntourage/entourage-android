## Why

La suite `androidTest` couvre **32,9 % des lignes** (18,9 % des branches) du code applicatif, mais surtout elle laisse des **parcours utilisateur critiques sans aucun filet** : le tunnel d'inscription n'est testé que sur les erreurs de formulaire du premier écran, et tout ce qui suit la création du compte (profil, zone, onboarding enrichi) est à 0 %. Une régression sur la porte d'entrée de l'app passerait aujourd'hui inaperçue jusqu'en production.

L'objectif de ce change est un **filet anti-régression sur les parcours critiques**, pas un pourcentage : la coverage JaCoCo sert d'indicateur de suivi, pas de cible.

## What Changes

**Mesure de référence (2026-09-29, Pixel 7a Android 17, `entourageDebug`)**
- Coverage instrumentée activée sur le buildType `debug` (`enableAndroidTestCoverage`, `enableUnitTestCoverage`) et tâche `:app:entourageDebugCoverageReport` qui exclut le code généré (databinding, `R`, `BuildConfig`, Glide).
- 97/98 tests verts ; seul `ConversationScenarioTest.conversation` échoue (« Failed to inject touch input »).
- Lignes 32,9 % (13 223 / 40 175), branches 18,9 %, méthodes 30,1 %, classes 44,0 %.

**Carte des parcours critiques**

| # | Parcours | Test existant | État |
|---|---|---|---|
| 1 | Inscription | `SignUpTest` (erreurs Phase 1) | Phase 1 72 %, **tout le reste 0 %** |
| 2 | Connexion | `LoginTest`, `ConnexionScenarioTest` | couvert (72 %) |
| 3 | Créer un événement | `CreationEvenementScenarioTest` | couvert (55–79 %) |
| 4 | Participer à un événement | aucun | `AboutEventFragment` 0 % |
| 5 | Messagerie | `ConversationScenarioTest` (instable) | 37 % |
| 6 | Signaler | aucun | `ReportModalFragment` 1 % |
| 7 | Groupes (membres, commentaires) | partiel | 0–44 % |

**Lot 1 (ce change) : onboarding après création du compte**
- Tests instrumentés (`afterLogin/`) couvrant les écrans post-SMS à partir du compte de test existant, déjà connecté :
  - Phase 3 (choix du profil / goal), `OnboardingZoneChoiceActivity`, et les écrans qui en découlent (association, partenaire, photo).
  - Onboarding enrichi (`EnhancedOnboarding` : intérêts, catégories, disponibilités, félicitations).
- Scénarios vérifiant les **redirections automatiques** de l'accueil vers ces écrans (onboarding enrichi non terminé ; profil manquant si le backend l'autorise).
- Chaque scénario restaure l'état du compte (goal, adresse, préférences locales).
- Mesure de coverage avant/après pour suivre l'effet.

**Hors périmètre**
- Phase 2 (saisie du code SMS) et appel `createUser` réel : nécessiteraient un backend simulé ou un code SMS fixe côté preprod.
- Backend simulé (MockWebServer) : écarté.
- Redirection « zone manquante » depuis l'accueil : l'API ne permet pas de vider l'adresse d'un compte ; l'écran de zone est couvert par lancement direct.
- Parcours 4 à 7 : lots ultérieurs, ordre à décider.
- Stabilisation de `ConversationScenarioTest` et tri de `unchecked/` : relèvent de `verify-integration-tests`.

## Capabilities

### New Capabilities
- Aucune.

### Modified Capabilities
- Aucune.

Ce change n'ajoute que des tests et ne modifie aucun comportement de l'app : `skip_specs: true` est positionné dans `.openspec.yaml`.

## Impact

- `app/src/androidTest/java/social/entourage/android/afterLogin/` : nouveaux scénarios d'onboarding (compte connecté) dans `afterLogin/onboarding/`. L'extension prévue de `afterLogin/enhanced_onboarding/EnhancedOnboardingTest.kt` a été abandonnée au rebase : develop l'a remplacé par `e2e/EnhancedOnboardingScenarioTest.kt`. Rien dans `beforeLogin/` pour ce lot (Phases 1–2 hors périmètre), ni dans `e2e/`.
- `app/build.gradle.kts` : configuration de coverage déjà en place (non commitée au moment de la rédaction).
- Compte de test staging (`TEST_ACCOUNT_LOGIN`) : `goal`, adresse et préférences modifiés pendant les tests puis restaurés. **Le mot de passe n'est jamais modifié.**
- **Une correction de production, découverte par les tests** : `OnboardingZoneChoiceActivity` pouvait n'afficher aucune suggestion d'adresse quand la saisie allait plus vite que Google Places (le filtrage local de l'`AutoCompleteTextView` vidait la liste). Voir `design.md`, D6. Sinon, aucune modification du code de production. Si un écran s'avère impossible à cibler de manière fiable (ex. absence d'identifiant), l'ajout d'un `testTag` ou d'un id serait discuté au cas par cas.
- Lien avec `verify-integration-tests` : la baseline de 32,9 % inclut les tests de `unchecked/` ; le tri de ce dossier peut la faire varier.
