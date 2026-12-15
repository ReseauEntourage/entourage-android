package social.entourage.android.profile.activities_settings

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.edit
import androidx.recyclerview.widget.LinearLayoutManager
import social.entourage.android.EntourageApplication
import social.entourage.android.R
import social.entourage.android.databinding.ActivityLanguageSettingsBinding
import social.entourage.android.language.LanguageAdapter
import social.entourage.android.language.LanguageItem
import social.entourage.android.language.LanguageManager
import social.entourage.android.language.OnLanguageClicked
import social.entourage.android.tools.updatePaddingForEdgeToEdge
import social.entourage.android.user.UserPresenter


class LanguageSettingsActivity : AppCompatActivity(), OnLanguageClicked {
    private lateinit var binding: ActivityLanguageSettingsBinding
    private var languages: MutableList<LanguageItem> = mutableListOf()
    private lateinit var adapter: LanguageAdapter
    private val userPresenter: UserPresenter by lazy { UserPresenter() }
    /** Langue retirée de l'app : on ne quitte l'écran qu'après avoir choisi une langue. */
    private val isLanguageMandatory by lazy { intent.getBooleanExtra(EXTRA_MANDATORY, false) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityLanguageSettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        updatePaddingForEdgeToEdge(binding.root)
        fillArray()
        handleValidateClick()
        handleCrossButton()
        adapter = LanguageAdapter(this, this)
        adapter.setData(languages)
        binding.rvLangue.layoutManager = LinearLayoutManager(this)
        binding.rvLangue.adapter = adapter

        initTranslationSwitch()

        if (isLanguageMandatory) {
            binding.iconCross.visibility = android.view.View.GONE
            onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
                override fun handleOnBackPressed() { /* pas de retour avant le choix */ }
            })
        }
    }

    private fun initTranslationSwitch() {
        val sharedPrefs = EntourageApplication.get().sharedPreferences
        val isTranslatedByDefault = sharedPrefs.getBoolean("translatedByDefault", true)
        binding.switchTranslation.isChecked = isTranslatedByDefault
    }

    private fun handleValidateClick() {
        binding.validate.setOnClickListener {
            // Tant qu'aucune langue disponible n'est choisie, on reste sur l'écran
            if (isLanguageMandatory && LanguageManager.needsLanguageReselection(this)) return@setOnClickListener
            // Sauvegarde de l'état du switch
            EntourageApplication.get().sharedPreferences.edit {
                putBoolean("translatedByDefault", binding.switchTranslation.isChecked)
            }

            // Mettre à jour le profil / logique si nécessaire
            // val id = EntourageApplication.me(this)?.id
            // if (id != null) {
            //     userPresenter.updateTranslationSettings(id, binding.switchTranslation.isChecked)
            // }

            // On ferme l'Activity
            finish()
        }
    }

    private fun fillArray() {
        val currentLanguageCode = LanguageManager.loadLanguageFromPreferences(this)
        languages = mutableListOf(
            LanguageItem(
                "Français",
                isSelected = LanguageManager.mapLanguageToCode("Français") == currentLanguageCode
            ),
            LanguageItem(
                "English",
                isSelected = LanguageManager.mapLanguageToCode("English") == currentLanguageCode
            ),
            LanguageItem(
                "العربية",
                isSelected = LanguageManager.mapLanguageToCode("العربية") == currentLanguageCode
            ),
            LanguageItem(
                "Español",
                isSelected = LanguageManager.mapLanguageToCode("Español") == currentLanguageCode
            )
        )
    }

    override fun onLangChanged(langItem: LanguageItem) {
        val langCode = LanguageManager.mapLanguageToCode(langItem.lang)
        LanguageManager.saveLanguageToPreferences(this, langCode)
        LanguageManager.setLocale(this, langCode)

        val id = EntourageApplication.me(this)?.id
        if (id != null) {
            userPresenter.updateLanguage(id, langCode)
        }

        languages.forEachIndexed { index, item ->
            if (item.lang == langItem.lang) {
                adapter.onItemChanged(index)
            }
        }

        binding.titleName.text = getString(R.string.select_language)
        binding.validate.text = getString(R.string.validate)
        recreate()
    }

    private fun handleCrossButton() {
        binding.iconCross.setOnClickListener {
            finish()
        }
    }

    companion object {
        const val TAG = "LanguageActivity"
        const val EXTRA_MANDATORY = "language_mandatory"
    }
}

