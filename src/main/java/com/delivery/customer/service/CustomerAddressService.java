package com.delivery.customer.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.customer.dto.AddressRequest;
import com.delivery.customer.dto.AddressResponse;
import com.delivery.customer.model.Customer;
import com.delivery.customer.model.CustomerAddress;
import com.delivery.customer.repository.CustomerAddressRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Delivery addresses of the signed-in customer.
 * <p>
 * Invariant: a customer with at least one address has exactly one primary ({@code is_default}) address.
 * <ul>
 *     <li>The first address always becomes primary.</li>
 *     <li>Marking an address primary unsets the previous primary.</li>
 *     <li>Deleting the primary address promotes the oldest remaining address.</li>
 * </ul>
 * Every change locks the customer row first, so concurrent requests cannot break the invariant.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CustomerAddressService {

    /** Upper bound for saved addresses per customer. */
    public static final int MAX_ADDRESSES = 20;

    private final CustomerService customerService;
    private final CustomerAddressRepository addressRepository;

    // not readOnly: a missing (legacy) customer profile is created on first access
    @Transactional
    public List<AddressResponse> list(UUID userId) {
        Customer customer = customerService.getMyCustomer(userId);
        return addresses(customer).stream().map(AddressResponse::from).toList();
    }

    @Transactional
    public AddressResponse get(UUID userId, UUID addressId) {
        Customer customer = customerService.getMyCustomer(userId);
        return AddressResponse.from(find(customer, addressId));
    }

    @Transactional
    public AddressResponse add(UUID userId, AddressRequest request) {
        Customer customer = customerService.lockMyCustomer(userId);
        List<CustomerAddress> existing = addresses(customer);
        if (existing.size() >= MAX_ADDRESSES) {
            throw new ApiException(ErrorCode.ADDRESS_LIMIT_REACHED,
                    "A customer can save at most " + MAX_ADDRESSES + " addresses.");
        }

        CustomerAddress address = new CustomerAddress();
        address.setCustomer(customer);
        CustomerAddressMapper.apply(address, request);

        boolean makeDefault = existing.isEmpty() || Boolean.TRUE.equals(request.isDefault());
        if (makeDefault) {
            unsetDefault(existing);
        }
        address.setDefaultAddress(makeDefault);
        address = addressRepository.saveAndFlush(address);
        log.info("Address added: customerId={} addressId={} default={}", customer.getId(), address.getId(), makeDefault);
        return AddressResponse.from(address);
    }

    /**
     * Replaces all fields of the address. {@code isDefault=true} makes it primary; {@code false}/{@code null}
     * keeps the current primary status (to change the primary, mark another address as primary).
     */
    @Transactional
    public AddressResponse update(UUID userId, UUID addressId, AddressRequest request) {
        Customer customer = customerService.lockMyCustomer(userId);
        CustomerAddress address = find(customer, addressId);
        CustomerAddressMapper.apply(address, request);
        if (Boolean.TRUE.equals(request.isDefault()) && !address.isDefaultAddress()) {
            makeDefault(customer, address);
        }
        addressRepository.flush();
        log.info("Address updated: customerId={} addressId={}", customer.getId(), addressId);
        return AddressResponse.from(address);
    }

    @Transactional
    public AddressResponse setDefault(UUID userId, UUID addressId) {
        Customer customer = customerService.lockMyCustomer(userId);
        CustomerAddress address = find(customer, addressId);
        if (!address.isDefaultAddress()) {
            makeDefault(customer, address);
            addressRepository.flush();
            log.info("Primary address changed: customerId={} addressId={}", customer.getId(), addressId);
        }
        return AddressResponse.from(address);
    }

    @Transactional
    public void delete(UUID userId, UUID addressId) {
        Customer customer = customerService.lockMyCustomer(userId);
        CustomerAddress address = find(customer, addressId);
        boolean wasDefault = address.isDefaultAddress();
        addressRepository.delete(address);
        addressRepository.flush();

        if (wasDefault) {
            // oldest remaining address becomes primary
            addresses(customer).stream().findFirst().ifPresent(next -> {
                next.setDefaultAddress(true);
                log.info("Primary address promoted: customerId={} addressId={}", customer.getId(), next.getId());
            });
        }
        log.info("Address deleted: customerId={} addressId={}", customer.getId(), addressId);
    }

    private void makeDefault(Customer customer, CustomerAddress address) {
        unsetDefault(addresses(customer));
        address.setDefaultAddress(true);
    }

    private static void unsetDefault(List<CustomerAddress> addresses) {
        addresses.forEach(a -> a.setDefaultAddress(false));
    }

    private List<CustomerAddress> addresses(Customer customer) {
        return addressRepository.findByCustomerIdOrderByDefaultAddressDescCreatedAtAsc(customer.getId());
    }

    /** 404 for unknown ids and for addresses of other customers (no information leak). */
    private CustomerAddress find(Customer customer, UUID addressId) {
        return addressRepository.findByIdAndCustomerId(addressId, customer.getId())
                .orElseThrow(() -> new ApiException(ErrorCode.ADDRESS_NOT_FOUND));
    }
}



