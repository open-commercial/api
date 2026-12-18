package org.opencommercial.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.opencommercial.model.Rol;
import org.opencommercial.model.TokenAccesoExcluido;
import org.opencommercial.repository.TokenAccesoExcluidoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = {AuthServiceImpl.class, MessageSource.class, AuthServiceImplTest.ClientConfig.class})
@TestPropertySource(locations = "classpath:application.properties")
class AuthServiceImplTest {

  @MockitoBean TokenAccesoExcluidoRepository tokenAccesoExcluidoRepository;
  @MockitoBean MessageSource messageSource;

  @TestConfiguration
  static class ClientConfig {
    @Bean
    RestClient.Builder restClientBuilder() {
      return RestClient.builder();
    }
  }

  @Autowired AuthServiceImpl authService;
  static final String BEARER_TOKEN_PREFIX = "Bearer";

  @Test
  void shouldGenerarJWT() {
    var token = authService.generarJWT(1L, List.of(Rol.VENDEDOR));
    assertTrue(!token.isEmpty() && !token.isBlank());
  }

  @Test
  void shouldEsAuthorizationHeaderValido() {
    when(tokenAccesoExcluidoRepository.findByToken(anyString())).thenReturn(null);
    var token = authService.generarJWT(1L, List.of(Rol.ADMINISTRADOR));
    assertTrue(authService.esAuthorizationHeaderValido(BEARER_TOKEN_PREFIX + " " + token));
    verify(tokenAccesoExcluidoRepository).findByToken(anyString());
  }

  @Test
  void shouldExcluirTokenAcceso() {
    var token = anyString();
    var tae = TokenAccesoExcluido.builder().token(token).build();
    when(tokenAccesoExcluidoRepository.findByToken(token)).thenReturn(null);
    when(tokenAccesoExcluidoRepository.save(tae)).thenReturn(tae);
    authService.excluirTokenAcceso(BEARER_TOKEN_PREFIX + " " + anyString());
    verify(tokenAccesoExcluidoRepository).findByToken(token);
    verify(tokenAccesoExcluidoRepository).save(tae);
  }

  @Test
  void shouldValidarRecaptchaConRestClient() {
    var builder = RestClient.builder();
    var server = MockRestServiceServer.bindTo(builder).build();
    var service = new AuthServiceImpl(
        builder, messageSource, tokenAccesoExcluidoRepository);
    ReflectionTestUtils.setField(service, "recaptchaSecretKey", "secret");
    ReflectionTestUtils.setField(service, "recaptchaTestKey", "test");

    server.expect(
            requestTo(
                "https://www.google.com/recaptcha/api/siteverify?secret=secret&response=token"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(withSuccess("{\"success\":true}", MediaType.APPLICATION_JSON));

    service.validarRecaptcha("token");

    server.verify();
  }
}
