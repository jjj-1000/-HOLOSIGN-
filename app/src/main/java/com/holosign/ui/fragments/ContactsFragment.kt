package com.holosign.ui.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.holosign.databinding.FragmentContactsBinding
import com.holosign.model.Contact
import com.holosign.ui.adapters.ContactAdapter
import android.content.Intent
import com.holosign.ui.CallActivity

class ContactsFragment : Fragment() {

    private var _binding: FragmentContactsBinding? = null
    private val binding get() = _binding!!

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseDatabase.getInstance().reference
    private lateinit var contactAdapter: ContactAdapter
    private val contactList = mutableListOf<Contact>()
    private var contactsListener: ValueEventListener? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentContactsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        setupRecyclerView()
        setupSearch()
        listenToContacts()

        binding.btnAddContact.setOnClickListener {
            showContactDialog(null)
        }
    }

    private fun setupRecyclerView() {
        contactAdapter = ContactAdapter(
            contacts = contactList,
            onCallClick = { contact -> initiateCall(contact.phone) },
            onEditClick = { contact -> showContactDialog(contact) },
            onDeleteClick = { contact -> showDeleteConfirmation(contact) }
        )
        binding.rvContacts.apply {
            layoutManager = LinearLayoutManager(context)
            adapter = contactAdapter
        }
    }

    private fun setupSearch() {
        binding.etSearch.addTextChangedListener { text ->
            contactAdapter.filter.filter(text.toString())
        }
    }

    private fun listenToContacts() {
        val uid = auth.currentUser?.uid ?: return
        contactsListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                contactList.clear()
                for (child in snapshot.children) {
                    val contact = child.getValue(Contact::class.java)
                    if (contact != null) {
                        contactList.add(contact)
                    }
                }
                updateUI()
            }

            override fun onCancelled(error: DatabaseError) {
                Toast.makeText(context, "Failed to load contacts", Toast.LENGTH_SHORT).show()
            }
        }
        db.child("users").child(uid).child("contacts").addValueEventListener(contactsListener!!)
    }

    private fun updateUI() {
        contactAdapter.updateData(contactList)
        if (contactList.isEmpty()) {
            binding.rvContacts.visibility = View.GONE
            binding.tvEmpty.visibility = View.VISIBLE
        } else {
            binding.rvContacts.visibility = View.VISIBLE
            binding.tvEmpty.visibility = View.GONE
        }
    }

    private fun showContactDialog(contact: Contact?) {
        val isEdit = contact != null
        val dialogView = LayoutInflater.from(context).inflate(com.holosign.R.layout.dialog_add_contact, null)
        val etName = dialogView.findViewById<TextInputEditText>(com.holosign.R.id.etName)
        val etPhone = dialogView.findViewById<TextInputEditText>(com.holosign.R.id.etPhone)

        if (isEdit) {
            etName.setText(contact?.name)
            etPhone.setText(contact?.phone)
        }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(if (isEdit) "Edit Contact" else "Add Contact")
            .setView(dialogView)
            .setPositiveButton("Save") { _, _ ->
                val name = etName.text.toString().trim()
                // Strip all non-digit characters to store in consistent format
                val phone = etPhone.text.toString().trim().replace(Regex("[^0-9]"), "")
                if (name.isEmpty()) {
                    Toast.makeText(context, "Name is required", Toast.LENGTH_SHORT).show()
                } else if (phone.length != 10) {
                    Toast.makeText(context, "Phone number must be exactly 10 digits", Toast.LENGTH_SHORT).show()
                } else {
                    saveContact(name, phone, contact?.uid)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun saveContact(name: String, phone: String, existingContactUid: String?) {
        val uid = auth.currentUser?.uid ?: return
        val contactUid = existingContactUid ?: db.child("users").child(uid).child("contacts").push().key ?: return
        val contact = Contact(name = name, phone = phone, uid = contactUid)
        
        db.child("users").child(uid).child("contacts").child(contactUid).setValue(contact)
            .addOnSuccessListener {
                Toast.makeText(context, "Contact saved", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener {
                Toast.makeText(context, "Failed to save contact", Toast.LENGTH_SHORT).show()
            }
    }

    private fun showDeleteConfirmation(contact: Contact) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Delete Contact")
            .setMessage("Are you sure you want to delete ${contact.name}?")
            .setPositiveButton("Delete") { _, _ ->
                deleteContact(contact)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun deleteContact(contact: Contact) {
        val uid = auth.currentUser?.uid ?: return
        db.child("users").child(uid).child("contacts").child(contact.uid).removeValue()
            .addOnSuccessListener {
                Toast.makeText(context, "Contact deleted", Toast.LENGTH_SHORT).show()
            }
    }

    private fun initiateCall(phone: String) {
        // Direct call implementation
        // For now, it could either pre-fill dialer or start a call.
        // Let's implement it like DialerFragment does if possible.
        // For simplicity, let's just trigger a call to this phone number via firebase
        // Find targetUid first
        val targetUidLookupRef = db.child("phoneToUid").child(phone)
        targetUidLookupRef.get().addOnSuccessListener { snapshot ->
            val targetUid = snapshot.getValue(String::class.java)
            if (targetUid != null) {
                val callRef = db.child("calls").push()
                val callId = callRef.key ?: return@addOnSuccessListener
                val currentUserUid = auth.currentUser?.uid ?: return@addOnSuccessListener
                
                // Get deaf mode pref
                val prefs = requireContext().getSharedPreferences("HoloSign", 0)
                val isDeafMode = prefs.getBoolean("DEAF_MODE", false)

                val call = com.holosign.model.Call(
                    callId = callId,
                    caller = currentUserUid,
                    callee = targetUid,
                    status = "ringing",
                    timestamp = System.currentTimeMillis(),
                    callerIsDeaf = isDeafMode
                )

                callRef.setValue(call).addOnSuccessListener {
                    val intent = Intent(requireContext(), CallActivity::class.java).apply {
                        putExtra("CALL_ID", callId)
                        putExtra("TARGET_UID", targetUid)
                        putExtra("IS_CALLER", true)
                        putExtra("START_TIME", System.currentTimeMillis())
                    }
                    startActivity(intent)
                }
            } else {
                Toast.makeText(context, "This contact is not on HoloSign yet", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        contactsListener?.let {
            val uid = auth.currentUser?.uid ?: return@let
            db.child("users").child(uid).child("contacts").removeEventListener(it)
        }
        _binding = null
    }
}
