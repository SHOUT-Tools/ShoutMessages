package org.fossify.messages.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import android.text.format.Formatter.formatShortFileSize
import org.fossify.messages.databinding.ItemSecureImageBinding
import org.fossify.messages.models.Message
import com.bumptech.glide.Glide
import org.fossify.messages.R

class ThumbnailsAdapter(
    private val images: List<Pair<Message, Long>>,
    private val fetchBytesSize: (Long) -> Long?
) : RecyclerView.Adapter<ThumbnailsAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemSecureImageBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemSecureImageBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val (message, attachmentId) = images[position]
        holder.binding.labelTapHere.text = "Sent by ${message.senderName.ifEmpty { message.senderPhoneNumber }}"
        
        val sizeInBytes = fetchBytesSize(attachmentId)
        if (sizeInBytes != null) {
            holder.binding.labelSize.text = formatShortFileSize(holder.itemView.context, sizeInBytes)
        } else {
            holder.binding.labelSize.text = "Unknown size"
        }

        holder.binding.imagePreview.setImageResource(R.drawable.ic_image_vector)
    }

    override fun getItemCount(): Int = images.size
}
