package dev.jamie.ddd.infrastructure.persistence.repository;

import dev.jamie.ddd.domain.repository.HiDomainRepository;
import org.springframework.stereotype.Repository;

@Repository
public class HiInfrastructureRepositoryImpl implements HiDomainRepository {

    @Override
    public String sayHi(String name) {
        return "Hi Infrastructure Repository " + name;
    }
}
