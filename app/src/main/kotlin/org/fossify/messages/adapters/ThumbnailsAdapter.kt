package org.fossify.messages.adapters

import android.text.format.Formatter.formatShortFileSize
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import org.fossify.messages.R
import org.fossify.messages.databinding.ItemSecureImageBinding
import tools.shout.mobile.models.Shout

class ThumbnailsAdapter(
    private val shouts: List<Shout>,
    private val fetchBytesSize: (attachmentId: Long) -> Long?
) : RecyclerView.Adapter<ThumbnailsAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemSecureImageBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemSecureImageBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val shout = shouts[position]

        val sender = shout.senderName.ifEmpty { shout.senderPhoneNumber }
        holder.binding.labelTapHere.text = "Sent by $sender"

        val attachmentId = shout.attachment?.id
        val sizeInBytes = attachmentId?.let { fetchBytesSize(it) }

        if (sizeInBytes != null) {
            holder.binding.labelSize.text = formatShortFileSize(holder.itemView.context, sizeInBytes)
        } else {
            holder.binding.labelSize.text = "Unknown size"
        }

        holder.binding.imagePreview.setImageResource(R.drawable.ic_image_vector)
    }

    override fun getItemCount(): Int = shouts.size
}
