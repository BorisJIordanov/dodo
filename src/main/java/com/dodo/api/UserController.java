package com.dodo.api;

import com.dodo.common.NotFoundException;
import com.dodo.security.AccountService;
import com.dodo.vehicle.PlateNumber;
import com.dodo.vehicle.UserAccount;
import com.dodo.vehicle.UserAccountRepository;
import com.dodo.vehicle.UserRole;
import com.dodo.vehicle.Vehicle;
import com.dodo.vehicle.VehicleRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * People and their cars. Only the staff connects a car to a person, because whoever owns a plate
 * sees where it has been parked.
 */
@RestController
@RequestMapping("/api/users")
class UserController {

    private final AccountService accounts;
    private final UserAccountRepository users;
    private final VehicleRepository vehicles;

    UserController(AccountService accounts, UserAccountRepository users, VehicleRepository vehicles) {
        this.accounts = accounts;
        this.users = users;
        this.vehicles = vehicles;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN') or #request.role().name() == 'DRIVER'")
    public UserView create(@Valid @RequestBody NewUser request) {
        return UserView.of(accounts.create(request.name(), request.email(), request.role(), request.password()));
    }

    @GetMapping
    List<UserView> byEmail(@RequestParam String email) {
        return users.findByEmail(UserAccount.normaliseEmail(email)).stream().map(UserView::of).toList();
    }

    @GetMapping("/{userId}")
    UserView one(@PathVariable UUID userId) {
        return UserView.of(findUser(userId));
    }

    @GetMapping("/{userId}/vehicles")
    List<VehicleView> vehicles(@PathVariable UUID userId) {
        return vehicles.findByOwnerIdOrderByPlate(findUser(userId).id()).stream().map(VehicleView::of).toList();
    }

    @PostMapping("/{userId}/vehicles")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public VehicleView registerVehicle(@PathVariable UUID userId, @Valid @RequestBody NewVehicle request) {
        UserAccount owner = findUser(userId);
        PlateNumber plate = new PlateNumber(request.plate());
        Vehicle vehicle = vehicles.findByPlate(plate).orElseGet(() -> vehicles.save(new Vehicle(plate)));
        vehicle.registerOwner(owner);
        return VehicleView.of(vehicle);
    }

    private UserAccount findUser(UUID userId) {
        return users.findById(userId).orElseThrow(() -> new NotFoundException("User", userId));
    }

    /** @param password null for a person who will not sign in */
    record NewUser(@NotBlank String name, @NotBlank @Email String email, @NotNull UserRole role, String password) {

        @Override
        public String toString() {
            return "NewUser[role=" + role + "]";
        }
    }

    record NewVehicle(@NotBlank String plate) {
    }
}
