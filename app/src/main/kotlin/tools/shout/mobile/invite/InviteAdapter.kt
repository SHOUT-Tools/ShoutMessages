package tools.shout.mobile.invite

import android.content.res.ColorStateList
import android.text.TextUtils
import android.util.TypedValue
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import com.bumptech.glide.Glide
import org.fossify.commons.adapters.MyRecyclerViewAdapter
import org.fossify.commons.databinding.ItemContactWithNumberBinding
import org.fossify.commons.extensions.getTextSize
import org.fossify.commons.helpers.SimpleContactsHelper
import org.fossify.commons.models.SimpleContact
import org.fossify.commons.views.MyRecyclerView
import org.fossify.messages.R
import org.fossify.messages.activities.SimpleActivity
import org.fossify.messages.databinding.ItemInviteShareLinkBinding

class InviteAdapter(
    activity: SimpleActivity,
    var contacts: ArrayList<SimpleContact>,
    recyclerView: MyRecyclerView,
    private val onShareLinkClick: () -> Unit,
    private val onContactClick: (SimpleContact) -> Unit
) : MyRecyclerViewAdapter(activity, recyclerView, { item ->
    if (item is SimpleContact) {
        onContactClick(item)
    }
}) {

    private val ITEM_SHARE_LINK = 1
    private val ITEM_CONTACT = 2
    private var fontSize = activity.getTextSize()

    override fun getActionMenuId() = 0
    override fun prepareActionMode(menu: Menu) {}
    override fun actionItemPressed(id: Int) {}
    override fun getSelectableItemCount() = contacts.size + 1
    override fun getIsItemSelectable(position: Int) = position > 0
    override fun getItemSelectionKey(position: Int) = if (position == 0) null else contacts.getOrNull(position - 1)?.rawId
    override fun getItemKeyPosition(key: Int) = contacts.indexOfFirst { it.rawId == key } + 1
    override fun onActionModeCreated() {}
    override fun onActionModeDestroyed() {}

    override fun getItemViewType(position: Int): Int {
        return if (position == 0) ITEM_SHARE_LINK else ITEM_CONTACT
    }

    override fun getItemCount(): Int {
        return contacts.size + 1
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return if (viewType == ITEM_SHARE_LINK) {
            val binding = ItemInviteShareLinkBinding.inflate(layoutInflater, parent, false)
            createViewHolder(binding.root)
        } else {
            val binding = ItemContactWithNumberBinding.inflate(layoutInflater, parent, false)
            createViewHolder(binding.root)
        }
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        if (getItemViewType(position) == ITEM_SHARE_LINK) {
            holder.itemView.setOnClickListener { onShareLinkClick() }
        } else {
            val contact = contacts[position - 1]
            holder.bindView(contact, allowSingleClick = true, allowLongClick = false) { itemView, _ ->
                setupContactView(itemView, contact)
            }
        }
    }

    private fun setupContactView(view: View, contact: SimpleContact) {
        ItemContactWithNumberBinding.bind(view).apply {
            itemContactName.apply {
                text = contact.name
                setTextColor(textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, fontSize * 1.2f)
            }

            view.context.apply {
                val backgroundColor = resources.getColor(R.color.ok_thanks_contacts_background, theme)
                itemContactImage.backgroundTintList = ColorStateList.valueOf(backgroundColor)
            }

            itemContactNumber.apply {
                text = TextUtils.join(", ", contact.phoneNumbers.map { it.normalizedNumber })
                setTextColor(textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, fontSize)
            }

            SimpleContactsHelper(activity).loadContactImage(contact.photoUri, itemContactImage, contact.name)
        }
    }

    override fun onViewRecycled(holder: ViewHolder) {
        super.onViewRecycled(holder)
        if (!activity.isDestroyed && !activity.isFinishing) {
            val viewType = holder.itemViewType
            if (viewType == ITEM_CONTACT) {
                val binding = ItemContactWithNumberBinding.bind(holder.itemView)
                Glide.with(activity).clear(binding.itemContactImage)
            }
        }
    }

    fun updateContacts(newContacts: ArrayList<SimpleContact>) {
        if (contacts.hashCode() != newContacts.hashCode()) {
            contacts = newContacts
            notifyDataSetChanged()
        }
    }
}
