package br.com.bossawebsolutions.bwserp.application.mapper;

import br.com.bossawebsolutions.bwserp.application.dto.ClienteDto;
import br.com.bossawebsolutions.bwserp.domain.entity.Cliente;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface ClienteMapper {

    ClienteDto.View view(Cliente e);
}
