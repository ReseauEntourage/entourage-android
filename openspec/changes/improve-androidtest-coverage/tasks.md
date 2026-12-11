## 1. Mesure et outillage

- [x] 1.1 Commiter la configuration de coverage de `app/build.gradle.kts` (plugin `jacoco`, `enableAndroidTestCoverage`/`enableUnitTestCoverage` sur `debug`, tâche `entourageDebugCoverageReport`) et vérifier que `./gradlew :app:entourageDebugCoverageReport` produit `app/build/reports/jacoco/entourageDebugCoverageReport/html/index.html`
- [x] 1.2 Archiver la baseline (coverage filtrée par fichier pour `onboarding/onboard/*` et `enhanced_onboarding/*`, total 32,9 % lignes) dans `design.md` ou en annexe, et vérifier que les chiffres correspondent au rapport XML actuel

## 2. Socle des scénarios d'onboarding

- [x] 2.1 Créer le package `afterLogin/onboarding/` et un helper d'instantané/restauration du compte de test `TEST_ACCOUNT_LOGIN` (goal, adresse principale, intérêts, préoccupations, engagements, disponibilités) et vérifier, via un scénario minimal, que les valeurs relues après restauration sont identiques à l'instantané
- [x] 2.2 Ajouter au helper la remise à l'état initial des préférences du garde-fou (`PREF_GATING_ZONE_SHOWN`, `PREF_GATING_ENHANCED_ONBOARDING_SHOWN`, `PREF_ENHANCED_ONBOARDING_COMPLETED`) et de `OnboardingStartActivity.FRAGMENT_NUMBER`, et vérifier que `SignUpTest` et `PreOnboardingTest` passent toujours après un scénario d'onboarding

## 3. Option 1 : lancement direct des écrans

- [x] 3.1 Scénario Phase 3 (`afterLogin/onboarding/`, étend `EntourageTestAfterLogin`) : lancer `OnboardingStartActivity` avec `FRAGMENT_NUMBER = 3`, choisir un profil, valider, et vérifier l'arrivée sur `OnboardingZoneChoiceActivity` ; restauration du goal vérifiée en fin de test
- [x] 3.2 Scénario choix de zone (`afterLogin/onboarding/`) : lancer `OnboardingZoneChoiceActivity.newIntent(...)`, saisir une adresse connue, sélectionner la première suggestion Places, valider, et vérifier la sortie de l'écran ; scénario ignoré via `Assume` si aucune suggestion n'arrive ; restauration de l'adresse vérifiée
- [x] 3.3 Étendre `afterLogin/enhanced_onboarding/EnhancedOnboardingTest.kt` (aujourd'hui limité aux 2 premières étapes) : parcourir intérêts, catégories, disponibilités jusqu'à l'écran de félicitations, et vérifier que `PREF_ENHANCED_ONBOARDING_COMPLETED` passe à `true` ; restauration des intérêts, préoccupations, engagements et disponibilités vérifiée — *abandonnée au rebase du 2026-12-11 : develop a remplacé ce test par `e2e/EnhancedOnboardingScenarioTest.kt`, qui couvre le parcours complet (voir `design.md`)*
- [x] 3.4 Évaluer les branches Association/Partner (`OnboardingAssociationChoiceActivity`, `PartnerOnboardingActivity`) : les couvrir si l'effet serveur est annulable, sinon limiter le test à l'affichage de l'écran, et consigner la décision dans `design.md`

## 4. Option 2 : redirections depuis l'accueil

- [x] 4.1 Scénario 2a (`afterLogin/onboarding/`) : `forceOnboarding(done = false)`, lancer `MainActivity`, et vérifier la redirection automatique vers `EnhancedOnboarding`
- [x] 4.2 Vérifier si le backend accepte `goal = ""` via `updateUserGoal` (appel manuel sur le compte de test puis relecture), et consigner le résultat dans `design.md`
- [x] 4.3 Scénario 2b (`afterLogin/onboarding/`, si 4.2 est positif) : goal vidé côté serveur et `PREF_GATING_ZONE_SHOWN` effacé, lancer `MainActivity`, et vérifier l'arrivée en Phase 3 ; sinon, scénario ignoré via `Assume`, avec la limite documentée

## 5. Vérification finale

- [x] 5.1 Lancer les nouveaux tests `afterLogin/onboarding/` et `EnhancedOnboardingTest` trois fois de suite sur le Pixel 7a et vérifier qu'ils passent à chaque fois et que le compte de test est identique avant et après (goal, adresse, intérêts)
- [x] 5.2 Relancer `createEntourageDebugCoverageReport` puis `entourageDebugCoverageReport`, comparer avec la baseline de 1.2 pour `onboarding/onboard/*` et `enhanced_onboarding/*`, et reporter les chiffres avant/après dans `design.md`
- [x] 5.3 Vérifier que les scénarios existants (`ConnexionScenarioTest`, `CreationEvenementScenarioTest`, `SignUpTest`, `MainActivityTest`) passent toujours après le lot
- [x] 5.4 Après le rebase sur develop : relancer `afterLogin/onboarding/` et `e2e/EnhancedOnboardingScenarioTest` trois fois, `PreOnboardingTest` et les scénarios de 5.3 une fois, et consigner les résultats dans `design.md` (la coverage n'est pas remesurée)
