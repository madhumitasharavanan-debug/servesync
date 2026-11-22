package com.servesync.servesync.config;

import com.servesync.servesync.entity.*;
import com.servesync.servesync.repository.*;
import com.servesync.servesync.service.AuthService;
import com.servesync.servesync.service.ReliabilityService;
import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/** Seeds service categories, an admin and (optionally) demo users so the app is usable immediately. */
@Component
public class DataSeeder implements CommandLineRunner {
    private final ServiceCategoryRepository categories;
    private final AdminRepository admins;
    private final CustomerRepository customers;
    private final WorkerRepository workers;
    private final BookingRepository bookings;
    private final FeedbackRepository feedbacks;
    private final ReliabilityService reliability;
    private final AuthService auth;
    @Value("${servesync.seed-demo:true}") boolean seedDemo;

    public DataSeeder(ServiceCategoryRepository categories, AdminRepository admins, CustomerRepository customers, WorkerRepository workers,
                      BookingRepository bookings, FeedbackRepository feedbacks, ReliabilityService reliability, AuthService auth) {
        this.categories = categories; this.admins = admins; this.customers = customers; this.workers = workers;
        this.bookings = bookings; this.feedbacks = feedbacks; this.reliability = reliability; this.auth = auth;
    }

    @Override
    public void run(String... args) {
        if (categories.count() == 0) {
            String[][] s = {{"Electrician", "Wiring, fittings, repairs"}, {"Plumber", "Leaks, taps, pipes"},
                    {"Carpenter", "Furniture and woodwork"}, {"Painter", "Interior and exterior painting"},
                    {"House Cleaning", "Home and community cleaning"}, {"AC Repair", "Servicing and repair"},
                    {"Gardening", "Garden upkeep"}};
            for (String[] x : s) { ServiceCategory c = new ServiceCategory(); c.name = x[0]; c.description = x[1]; categories.save(c); }
        }
        if (admins.findByUsername("admin").isEmpty()) {
            Admin a = new Admin(); a.username = "admin"; a.name = "Cooperative Admin"; a.passwordHash = auth.hash("admin123"); admins.save(a);
        }
        if (!seedDemo || customers.findByPhone("9000000001").isPresent()) return;

        Customer c = new Customer(); c.name = "Demo Customer"; c.phone = "9000000001"; c.area = "Erode";
        c.passwordHash = auth.hash("customer123"); customers.save(c);

        Worker ravi = worker("Ravi Kumar", "9100000001", "Electrician", 5, "Erode, Perundurai");
        worker("Karthik S", "9100000002", "Electrician", 2, "Erode");          // new worker -> NOT RATED YET
        worker("Suresh M", "9100000003", "Plumber", 3, "Erode");
        worker("Meena R", "9100000004", "House Cleaning", 4, "Erode, Bhavani");
        Worker pending = new Worker();                                          // shows the admin verification queue
        pending.name = "Anand P"; pending.phone = "9100000005"; pending.skill = "Carpenter"; pending.experienceYears = 6;
        pending.serviceArea = "Erode"; pending.passwordHash = auth.hash("worker123"); workers.save(pending);

        // Real history for Ravi so his Reliability Score is data-driven (not hard-coded)
        for (int i = 0; i < 6; i++) {
            Booking b = new Booking();
            b.customerId = c.id; b.workerId = ravi.id; b.serviceName = "Electrician"; b.location = "Erode";
            b.serviceDate = LocalDate.now().minusDays(10 + i); b.preferredTime = "MORNING"; b.status = Status.COMPLETED;
            b.paymentStatus = "PAID"; b.scheduledCompletion = b.serviceDate.atTime(12, 0);
            boolean late = i == 5;
            b.actualCompletion = b.serviceDate.atTime(late ? 12 : 11, late ? 40 : 30);
            b.onTime = !late; b.workerMarkedComplete = true;
            bookings.save(b);
            Feedback f = new Feedback();
            f.bookingId = b.id; f.workerId = ravi.id; f.customerId = c.id;
            f.overallRating = i % 2 == 0 ? 5 : 4; f.onTime = !late; f.completedProperly = true;
            f.workerBehaviour = 5; f.serviceQuality = f.overallRating; f.comments = "Seed data";
            feedbacks.save(f);
        }
        reliability.recalculate(ravi.id);
    }

    private Worker worker(String name, String phone, String skill, int exp, String area) {
        Worker w = new Worker();
        w.name = name; w.phone = phone; w.skill = skill; w.experienceYears = exp; w.serviceArea = area;
        w.passwordHash = auth.hash("worker123"); w.verificationStatus = Verification.VERIFIED;
        return workers.save(w);
    }
}
