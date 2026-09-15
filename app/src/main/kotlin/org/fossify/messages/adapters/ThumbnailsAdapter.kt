package org.fossify.messages.adapters

import android.text.format.Formatter.formatShortFileSize
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.request.RequestOptions
import org.fossify.messages.R
import org.fossify.messages.databinding.ItemSecureImageBinding
import tools.shout.mobile.models.Shout

class ThumbnailsAdapter(
    private val shouts: List<Shout>,
    private val showThumbnails: Boolean,
    private val attachmentSizes: Map<Long, Long>,
    private val fetchBytes: (attachmentId: Long) -> ByteArray?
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

        val attachmentId = shout.attachment?.attachments?.firstOrNull()?.id
        
        val sizeInBytes = attachmentId?.let { attachmentSizes[it] }

        if (sizeInBytes != null) {
            holder.binding.labelSize.text = formatShortFileSize(holder.itemView.context, sizeInBytes)

            if (showThumbnails) {
                val bytes = fetchBytes(attachmentId)
                if (bytes != null) {
                    val options = RequestOptions()
                        .diskCacheStrategy(DiskCacheStrategy.NONE)
                        .skipMemoryCache(true)
                        .centerCrop()

                    Glide.with(holder.itemView.context)
                        .load(bytes)
                        .apply(options)
                        .into(holder.binding.imagePreview)
                } else {
                    holder.binding.imagePreview.setImageResource(R.drawable.ic_image_vector)
                }
            } else {
                holder.binding.imagePreview.setImageResource(R.drawable.ic_image_vector)
            }
        } else {
            holder.binding.labelSize.text = "Unknown size"
            holder.binding.imagePreview.setImageResource(R.drawable.ic_image_vector)
        }
    }

    override fun getItemCount(): Int = shouts.size
}
