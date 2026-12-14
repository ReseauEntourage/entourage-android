package social.entourage.android.home

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.fragment.app.DialogFragment
import social.entourage.android.databinding.FragmentHomeCongratPopBinding

/**
 * Fenêtre de félicitations du parcours de bienvenue : carte centrée par-dessus l'accueil assombri,
 * photo en haut, confettis qui coulent en continu.
 */
class HomeCongratPopFragment : DialogFragment() {

    private var _binding: FragmentHomeCongratPopBinding? = null
    val binding: FragmentHomeCongratPopBinding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeCongratPopBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.6f)
        }
        return dialog
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Les confettis coulent en permanence tant que la fenêtre est affichée (ils s'arrêtent à sa fermeture).
        binding.confettiView.start()

        binding.btnLetsGo.setOnClickListener { dismiss() }
        binding.uiPopClose.setOnClickListener { dismiss() }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        val TAG: String? = HomeCongratPopFragment::class.java.simpleName

        @JvmStatic
        fun newInstance() = HomeCongratPopFragment()
    }
}
