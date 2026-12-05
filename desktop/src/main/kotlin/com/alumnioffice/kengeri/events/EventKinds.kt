package com.alumnioffice.kengeri.events

import com.alumnioffice.kengeri.data.EventItem
import com.alumnioffice.kengeri.data.now

/** The kinds of [EventItem]. */
object K {
    const val META = "META"            // one per event: capacity, fee, linked fund, Google Form links, completion
    const val REG = "REG"              // registration / attendee
    const val FIELD = "FIELD"          // registration form question
    const val BUDGET = "BUDGET"
    const val EXPENSE = "EXPENSE"
    const val SPONSOR = "SPONSOR"
    const val INCOME = "INCOME"        // alumni contributions and other income
    const val VENUE = "VENUE"
    const val VENDOR = "VENDOR"
    const val SPEAKER = "SPEAKER"
    const val VOLUNTEER = "VOLUNTEER"
    const val EQUIPMENT = "EQUIPMENT"
    const val LOGISTICS = "LOGISTICS"
    const val TASK = "TASK"
    const val MILESTONE = "MILESTONE"
    const val CHECK = "CHECK"
    const val SESSION = "SESSION"
    const val DOC = "DOC"
    const val FEEDBACK = "FEEDBACK"
    const val MSG = "MSG"              // log of messages sent
}

object RegStatus {
    const val REGISTERED = "Registered"
    const val CONFIRMED = "Confirmed"
    const val WAITLISTED = "Waitlisted"
    const val CANCELLED = "Cancelled"
    const val ATTENDED = "Attended"
    const val NO_SHOW = "No-show"
    val all = listOf(REGISTERED, CONFIRMED, WAITLISTED, ATTENDED, NO_SHOW, CANCELLED)
}

enum class FT { TEXT, MULTI, MONEY, NUMBER, DATE, TIME, EMAIL, PHONE, CHOICE }

class FieldSpec(val key: String, val label: String, val type: FT = FT.TEXT, val options: List<String> = emptyList())

class KindSpec(
    val kind: String,
    val label: String,
    val singular: String,
    val fields: List<FieldSpec>,
    val statuses: List<String> = emptyList(),
    val doneStatuses: Set<String> = emptySet(),
    val help: String = "",
)

private val BUDGET_CATS = listOf("Venue", "Food & refreshments", "Printing & publicity", "Speaker honorarium", "Travel & accommodation",
    "Mementos & gifts", "Decoration", "AV & equipment", "Photography & video", "Miscellaneous")

object Kinds {
    val specs: Map<String, KindSpec> = listOf(
        KindSpec(K.BUDGET, "Budget plan", "budget line", listOf(
            FieldSpec("title", "Item"), FieldSpec("category", "Category", FT.CHOICE, BUDGET_CATS),
            FieldSpec("amount", "Planned amount (₹)", FT.MONEY), FieldSpec("notes", "Notes", FT.MULTI)),
            help = "Plan the cost of each item. Expenses are compared with this plan by category."),
        KindSpec(K.EXPENSE, "Expenses", "expense", listOf(
            FieldSpec("title", "Expense"), FieldSpec("category", "Category", FT.CHOICE, BUDGET_CATS),
            FieldSpec("amount", "Amount (₹)", FT.MONEY), FieldSpec("date", "Date", FT.DATE),
            FieldSpec("person", "Paid to / vendor"), FieldSpec("code", "Bill or receipt no."), FieldSpec("notes", "Notes", FT.MULTI)),
            statuses = listOf("Unpaid", "Paid"), doneStatuses = setOf("Paid")),
        KindSpec(K.SPONSOR, "Sponsorships", "sponsor", listOf(
            FieldSpec("title", "Sponsor (company or person)"),
            FieldSpec("category", "Type", FT.CHOICE, listOf("Title sponsor", "Co-sponsor", "Alumni sponsor", "In-kind", "Media partner")),
            FieldSpec("amount", "Committed (₹)", FT.MONEY), FieldSpec("amount2", "Received (₹)", FT.MONEY),
            FieldSpec("person", "Contact person"), FieldSpec("email", "E-mail", FT.EMAIL), FieldSpec("phone", "Phone", FT.PHONE),
            FieldSpec("notes", "Benefits offered / in-kind items", FT.MULTI)),
            statuses = listOf("Approached", "Confirmed", "Received", "Declined"), doneStatuses = setOf("Received")),
        KindSpec(K.INCOME, "Alumni contributions & income", "contribution", listOf(
            FieldSpec("title", "From (name)"),
            FieldSpec("category", "Type", FT.CHOICE, listOf("Alumni contribution", "Registration fees (offline)", "Donation", "Other income")),
            FieldSpec("amount", "Amount (₹)", FT.MONEY), FieldSpec("date", "Date", FT.DATE),
            FieldSpec("code", "Receipt / UTR no."), FieldSpec("email", "E-mail", FT.EMAIL), FieldSpec("notes", "Notes", FT.MULTI)),
            help = "Money received for this event. Gifts to an endowment fund are recorded under Endowment and shown here when the fund is linked."),
        KindSpec(K.VENUE, "Venues", "venue", listOf(
            FieldSpec("title", "Venue / hall"), FieldSpec("amount", "Capacity (seats)", FT.NUMBER), FieldSpec("amount2", "Cost (₹)", FT.MONEY),
            FieldSpec("date", "Booked for", FT.DATE), FieldSpec("time", "From", FT.TIME), FieldSpec("endTime", "To", FT.TIME),
            FieldSpec("person", "Contact person"), FieldSpec("phone", "Phone", FT.PHONE), FieldSpec("code", "Booking reference"),
            FieldSpec("notes", "Facilities (projector, mics, seating…)", FT.MULTI)),
            statuses = listOf("Enquired", "Requested", "Booked", "Cancelled"), doneStatuses = setOf("Booked")),
        KindSpec(K.VENDOR, "Vendors", "vendor", listOf(
            FieldSpec("title", "Vendor"),
            FieldSpec("category", "Service", FT.CHOICE, listOf("Catering", "Printing", "Sound & lights", "Photography & video", "Decoration", "Transport", "Mementos", "Other")),
            FieldSpec("amount", "Agreed amount (₹)", FT.MONEY), FieldSpec("amount2", "Paid (₹)", FT.MONEY),
            FieldSpec("person", "Contact person"), FieldSpec("phone", "Phone", FT.PHONE), FieldSpec("email", "E-mail", FT.EMAIL),
            FieldSpec("notes", "Order details", FT.MULTI)),
            statuses = listOf("Enquired", "Quoted", "Confirmed", "Delivered", "Paid"), doneStatuses = setOf("Delivered", "Paid")),
        KindSpec(K.SPEAKER, "Speakers & guests", "speaker", listOf(
            FieldSpec("title", "Name"), FieldSpec("category", "Designation & organisation"),
            FieldSpec("notes", "Topic / short bio", FT.MULTI), FieldSpec("email", "E-mail", FT.EMAIL), FieldSpec("phone", "Phone", FT.PHONE),
            FieldSpec("amount", "Honorarium (₹)", FT.MONEY), FieldSpec("person", "Office contact / host")),
            statuses = listOf("Invited", "Confirmed", "Travel arranged", "Thanked", "Declined"), doneStatuses = setOf("Confirmed", "Travel arranged", "Thanked")),
        KindSpec(K.VOLUNTEER, "Alumni volunteers", "volunteer", listOf(
            FieldSpec("title", "Name"),
            FieldSpec("category", "Role", FT.CHOICE, listOf("Registration desk", "Hospitality", "Stage & AV", "Photography", "Logistics", "Guest care", "Anchor / MC", "Social media", "Other")),
            FieldSpec("email", "E-mail", FT.EMAIL), FieldSpec("phone", "Phone", FT.PHONE),
            FieldSpec("date", "Shift date", FT.DATE), FieldSpec("time", "From", FT.TIME), FieldSpec("endTime", "To", FT.TIME),
            FieldSpec("notes", "Duties", FT.MULTI)),
            statuses = listOf("Assigned", "Notified", "Confirmed", "Done"), doneStatuses = setOf("Confirmed", "Done"),
            help = "Volunteers with an e-mail are notified of their role and duties automatically when automation is on."),
        KindSpec(K.EQUIPMENT, "Equipment", "equipment item", listOf(
            FieldSpec("title", "Item"), FieldSpec("amount", "Quantity", FT.NUMBER),
            FieldSpec("category", "Type", FT.CHOICE, listOf("AV (projector, mics, speakers)", "Furniture", "Stationery", "IT & laptops", "Decoration", "Banners & standees", "Other")),
            FieldSpec("person", "Responsible"), FieldSpec("notes", "Source / notes", FT.MULTI)),
            statuses = listOf("Needed", "Requested", "Arranged", "In use", "Returned"), doneStatuses = setOf("Arranged", "In use", "Returned")),
        KindSpec(K.LOGISTICS, "Logistics", "logistics item", listOf(
            FieldSpec("title", "What"),
            FieldSpec("category", "Area", FT.CHOICE, listOf("Transport", "Food & refreshments", "Accommodation", "Signage & printing", "Mementos & gifts", "Security & parking", "Other")),
            FieldSpec("person", "Responsible"), FieldSpec("date", "Due", FT.DATE), FieldSpec("time", "Time", FT.TIME), FieldSpec("notes", "Details", FT.MULTI)),
            statuses = listOf("Planned", "In progress", "Done"), doneStatuses = setOf("Done")),
        KindSpec(K.TASK, "Tasks", "task", listOf(
            FieldSpec("title", "Task"), FieldSpec("person", "Assigned to"), FieldSpec("email", "Assignee e-mail (for deadline reminders)", FT.EMAIL),
            FieldSpec("date", "Deadline", FT.DATE), FieldSpec("category", "Priority", FT.CHOICE, listOf("High", "Normal", "Low")),
            FieldSpec("notes", "Details", FT.MULTI)),
            statuses = listOf("To do", "In progress", "Blocked", "Done"), doneStatuses = setOf("Done")),
        KindSpec(K.MILESTONE, "Milestones", "milestone", listOf(
            FieldSpec("title", "Milestone"), FieldSpec("date", "Target date", FT.DATE), FieldSpec("notes", "Notes", FT.MULTI)),
            statuses = listOf("Pending", "Reached"), doneStatuses = setOf("Reached")),
        KindSpec(K.CHECK, "Event checklist", "checklist item", listOf(
            FieldSpec("title", "Item"), FieldSpec("category", "Stage", FT.CHOICE, listOf("Before the event", "On the day", "After the event")),
            FieldSpec("person", "Responsible")),
            statuses = listOf("Open", "Done"), doneStatuses = setOf("Done")),
        KindSpec(K.SESSION, "Agenda", "session", listOf(
            FieldSpec("title", "Session title"),
            FieldSpec("category", "Type", FT.CHOICE, SESSION_TYPES),
            FieldSpec("person", "Speaker(s) / host"), FieldSpec("time", "Start time", FT.TIME), FieldSpec("amount", "Duration (minutes)", FT.NUMBER),
            FieldSpec("code", "Hall / stage"), FieldSpec("notes", "Details", FT.MULTI))),
        KindSpec(K.FEEDBACK, "Feedback", "response", listOf(
            FieldSpec("title", "Respondent (optional)"), FieldSpec("amount", "Rating (1–5)", FT.NUMBER),
            FieldSpec("category", "Respondent type", FT.CHOICE, listOf("Alumni", "Student", "Faculty", "Guest", "Other")),
            FieldSpec("notes", "Comments", FT.MULTI), FieldSpec("date", "Date", FT.DATE))),
        KindSpec(K.FIELD, "Registration form", "question", listOf(
            FieldSpec("title", "Question"), FieldSpec("category", "Answer type", FT.CHOICE, listOf("Text", "Number", "E-mail", "Phone", "Choice", "Yes / No", "Date")),
            FieldSpec("notes", "Choices (comma-separated, for Choice)"), FieldSpec("status", "Required", FT.CHOICE, listOf("Optional", "Required")))),
        KindSpec(K.DOC, "Documents", "document", listOf(
            FieldSpec("title", "Name"), FieldSpec("category", "Type", FT.CHOICE, DOC_TYPES), FieldSpec("notes", "Link or text", FT.MULTI))),
    ).associateBy { it.kind }

    fun spec(kind: String) = specs.getValue(kind)

    fun get(i: EventItem, key: String): String = when (key) {
        "title" -> i.title; "person" -> i.person; "email" -> i.email; "phone" -> i.phone; "category" -> i.category
        "status" -> i.status; "date" -> i.date; "time" -> i.time; "endTime" -> i.endTime; "code" -> i.code; "notes" -> i.notes
        "amount" -> num(i.amount); "amount2" -> num(i.amount2)
        else -> ""
    }

    fun set(i: EventItem, key: String, v: String): EventItem = when (key) {
        "title" -> i.copy(title = v); "person" -> i.copy(person = v); "email" -> i.copy(email = v.trim()); "phone" -> i.copy(phone = v)
        "category" -> i.copy(category = v); "status" -> i.copy(status = v); "date" -> i.copy(date = v); "time" -> i.copy(time = v)
        "endTime" -> i.copy(endTime = v); "code" -> i.copy(code = v); "notes" -> i.copy(notes = v)
        "amount" -> i.copy(amount = v.replace(",", "").toDoubleOrNull() ?: 0.0)
        "amount2" -> i.copy(amount2 = v.replace(",", "").toDoubleOrNull() ?: 0.0)
        else -> i
    }.copy(updatedAt = now())

    private fun num(d: Double) = if (d == 0.0) "" else if (d % 1.0 == 0.0) d.toLong().toString() else d.toString()

    fun isDone(i: EventItem) = i.status in (specs[i.kind]?.doneStatuses ?: emptySet())
}

val SESSION_TYPES = listOf("Welcome / inauguration", "Keynote", "Speaker session", "Panel discussion", "Networking", "Break", "Lunch / dinner",
    "Cultural programme", "Awards / felicitation", "Vote of thanks", "Other")
val DOC_TYPES = listOf("Document", "Invitation template", "Brochure", "Photo", "Video", "Certificate", "Other")

/** A ready-made checklist the office can add in one tap. */
val STANDARD_CHECKLIST = listOf(
    "Before the event" to "Fix date, time and budget with the Head of Office",
    "Before the event" to "Book the venue",
    "Before the event" to "Confirm speakers and chief guest",
    "Before the event" to "Design and approve the flyer",
    "Before the event" to "Open registrations (form and link)",
    "Before the event" to "Send invitations to alumni",
    "Before the event" to "Arrange sound, projector and microphones",
    "Before the event" to "Order refreshments and mementos",
    "Before the event" to "Assign volunteers and brief them",
    "Before the event" to "Send reminders to registered alumni",
    "On the day" to "Set up the registration desk with the QR check-in",
    "On the day" to "Test AV and presentation laptop",
    "On the day" to "Welcome speakers and guests",
    "On the day" to "Take photographs and videos",
    "After the event" to "Send thank-you e-mails and certificates",
    "After the event" to "Collect feedback",
    "After the event" to "Settle vendor bills and record expenses",
    "After the event" to "Write the activity report and save it to Drive",
)

/** Event settings kept in the event's META item. */
object Meta {
    const val CAPACITY = "capacity"
    const val FEE = "fee"
    const val FUND = "fundId"
    const val FORM_URL = "formUrl"             // Google Form (registration) link for alumni
    const val RESPONSES_CSV = "responsesCsv"   // published CSV of the form's response sheet
    const val FEEDBACK_URL = "feedbackUrl"     // feedback form link sent in follow-ups
    const val FEEDBACK_CSV = "feedbackCsv"
    const val COMPLETED = "completedAt"
    const val AUTO = "automation"              // "off" turns automation off for this event
    fun id(eventId: String) = "meta-$eventId"
}
