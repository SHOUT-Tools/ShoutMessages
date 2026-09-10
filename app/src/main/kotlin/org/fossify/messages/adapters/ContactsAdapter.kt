package org.fossify.messages.adapters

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
import org.fossify.messages.activities.SimpleActivity
import org.fossify.messages.databinding.ItemNewContactBinding
import tools.shout.mobile.utils.contacts.ShoutContactsHelper

class ContactsAdapter(
    activity: SimpleActivity, var contacts: ArrayList<SimpleContact>, recyclerView: MyRecyclerView, val showNewContact: Boolean = false, itemClick: (Any) -> Unit
) : MyRecyclerViewAdapter(activity, recyclerView, itemClick) {

    private val ITEM_NEW_CONTACT = 1
    private val ITEM_CONTACT = 2
    private var fontSize = activity.getTextSize()

    override fun getActionMenuId() = 0

    override fun prepareActionMode(menu: Menu) {}

    override fun actionItemPressed(id: Int) {}

    override fun getSelectableItemCount() = contacts.size + if (showNewContact) 1 else 0

    override fun getIsItemSelectable(position: Int) = if (showNewContact) position > 0 else true

    override fun getItemSelectionKey(position: Int) = if (showNewContact) {
        if (position == 0) null else contacts.getOrNull(position - 1)?.rawId
    } else {
        contacts.getOrNull(position)?.rawId
    }

    override fun getItemKeyPosition(key: Int) = contacts.indexOfFirst { it.rawId == key } + if (showNewContact) 1 else 0

    override fun onActionModeCreated() {}

    override fun onActionModeDestroyed() {}

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return if (viewType == ITEM_NEW_CONTACT) {
            val binding = ItemNewContactBinding.inflate(layoutInflater, parent, false)
            createViewHolder(binding.root)
        } else {
            val binding = ItemContactWithNumberBinding.inflate(layoutInflater, parent, false)
            createViewHolder(binding.root)
        }
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        if (getItemViewType(position) == ITEM_NEW_CONTACT) {
            holder.itemView.setOnClickListener { itemClick("new_contact") }
        } else {
            val contact = contacts[if (showNewContact) position - 1 else position]
            holder.bindView(contact, allowSingleClick = true, allowLongClick = false) { itemView, _ ->
                setupView(itemView, contact)
            }
        }
        bindViewHolder(holder)
    }

    override fun getItemCount() = contacts.size + if (showNewContact) 1 else 0

    override fun getItemViewType(position: Int): Int {
        return if (showNewContact && position == 0) ITEM_NEW_CONTACT else ITEM_CONTACT
    }

    fun updateContacts(newContacts: ArrayList<SimpleContact>) {
        val oldHashCode = contacts.hashCode()
        val newHashCode = newContacts.hashCode()
        if (newHashCode != oldHashCode) {
            contacts = newContacts
            notifyDataSetChanged()
        }
    }

    private fun setupView(view: View, contact: SimpleContact) {
        ItemContactWithNumberBinding.bind(view).apply {
            itemContactName.apply {
                text = contact.name
                setTextColor(textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, fontSize * 1.2f)
            }

            itemContactNumber.apply {
                text = TextUtils.join(", ", contact.phoneNumbers.map { it.normalizedNumber })
                setTextColor(textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, fontSize)
            }

            ShoutContactsHelper.loadContactImage(view.context,contact.photoUri, itemContactImage, contact.name)
        }
    }

    override fun onViewRecycled(holder: ViewHolder) {
        super.onViewRecycled(holder)
        if (!activity.isDestroyed && !activity.isFinishing) {
            val binding = ItemContactWithNumberBinding.bind(holder.itemView)
            Glide.with(activity).clear(binding.itemContactImage)
        }
    }
}
