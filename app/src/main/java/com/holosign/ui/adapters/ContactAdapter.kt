package com.holosign.ui.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Filter
import android.widget.Filterable
import androidx.recyclerview.widget.RecyclerView
import com.holosign.databinding.ItemContactBinding
import com.holosign.model.Contact
import java.util.Locale

class ContactAdapter(
    private var contacts: List<Contact>,
    private val onCallClick: (Contact) -> Unit,
    private val onEditClick: (Contact) -> Unit,
    private val onDeleteClick: (Contact) -> Unit
) : RecyclerView.Adapter<ContactAdapter.ContactViewHolder>(), Filterable {

    private var filteredContacts: List<Contact> = contacts

    inner class ContactViewHolder(val binding: ItemContactBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ContactViewHolder {
        val binding = ItemContactBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ContactViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ContactViewHolder, position: Int) {
        val contact = filteredContacts[position]
        holder.binding.apply {
            tvContactName.text = contact.name
            tvContactPhone.text = contact.phone
            
            // Generate initials
            tvInitials.text = contact.name.split(" ")
                .filter { it.isNotEmpty() }
                .take(2)
                .joinToString("") { it[0].toString().uppercase() }

            btnCallAction.setOnClickListener { onCallClick(contact) }
            btnEditAction.setOnClickListener { onEditClick(contact) }
            btnDeleteAction.setOnClickListener { onDeleteClick(contact) }
        }
    }

    override fun getItemCount(): Int = filteredContacts.size

    fun updateData(newContacts: List<Contact>) {
        this.contacts = newContacts
        this.filteredContacts = newContacts
        notifyDataSetChanged()
    }

    override fun getFilter(): Filter {
        return object : Filter() {
            override fun performFiltering(constraint: CharSequence?): FilterResults {
                val query = constraint?.toString()?.lowercase(Locale.getDefault()) ?: ""
                val resultsList = if (query.isEmpty()) {
                    contacts
                } else {
                    contacts.filter {
                        it.name.lowercase(Locale.getDefault()).contains(query) ||
                        it.phone.contains(query)
                    }
                }
                return FilterResults().apply { values = resultsList }
            }

            @Suppress("UNCHECKED_CAST")
            override fun publishResults(constraint: CharSequence?, results: FilterResults?) {
                filteredContacts = results?.values as List<Contact>
                notifyDataSetChanged()
            }
        }
    }
}
