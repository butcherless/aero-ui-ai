package app.pages

import app.api.CountriesApi
import app.api.Http.given
import app.components.EntityCrudPage
import app.components.EntityForm
import app.components.EntityListSpec
import app.components.FormField
import app.components.FormValues.*
import app.models.CountryDto
import app.models.CreateCountryRequest
import app.models.UpdateCountryRequest
import com.raquo.laminar.api.L.*

object CountriesPage {

  private val sampleData = List(
    CountryDto("ES", "Spain"),
    CountryDto("FR", "France"),
    CountryDto("PT", "Portugal"),
    CountryDto("GB", "United Kingdom")
  )

  private def editForm(
      item: CountryDto,
      onSaved: CountryDto => Unit,
      onDeleted: () => Unit,
      onCancel: () => Unit
  ): HtmlElement = {
    val nameVar = Var(item.name)

    EntityForm.edit(
      "Selected country",
      List(FormField.readOnly("Code", item.code), FormField.text("Name", nameVar)),
      save = () => CountriesApi.update(item.code, UpdateCountryRequest(nameVar.trimmed)),
      delete = () => CountriesApi.delete(item.code),
      onSaved,
      onDeleted,
      onCancel
    )
  }

  private def createForm(onCreated: CountryDto => Unit, onCancel: () => Unit): HtmlElement = {
    val codeVar = Var("")
    val nameVar = Var("")

    EntityForm.create(
      "New country",
      List(FormField.text("Code (ISO 3166-1 alpha-2)", codeVar, "ES"), FormField.text("Name", nameVar, "Spain")),
      () => CountriesApi.create(CreateCountryRequest(codeVar.code, nameVar.trimmed)),
      onCreated,
      onCancel
    )
  }

  // The backend's name filter requires at least this many characters; EntityCrudPage's minSearchLength keeps shorter
  // queries from ever reaching fetchPage at all (except when cleared back to empty).
  private val MinNameSearchLength = 3
  private def nameFilter(query: String): Option[String] = Option.when(query.trim.nonEmpty)(query.trim)

  private val columns: List[(String, CountryDto => String)] = List("Code" -> (_.code), "Name" -> (_.name))

  private val rowKey: CountryDto => String = _.code

  private def matchesSearch(c: CountryDto, needle: String): Boolean =
    c.name.toLowerCase.contains(needle) || c.code.toLowerCase.contains(needle)

  private val listSpec = EntityListSpec[CountryDto](
    title = "Countries",
    searchPlaceholder = "Search country by name (3+ characters)…",
    columns = columns,
    rowKey = rowKey,
    matchesSearch = matchesSearch,
    sampleData = sampleData,
    fetchPage = (page, query) => CountriesApi.list(name = nameFilter(query), page = page),
    serverSearch = true,
    minSearchLength = MinNameSearchLength
  )

  def apply(): HtmlElement = EntityCrudPage(listSpec, createForm, editForm)

  def readOnly(): HtmlElement = EntityCrudPage.readOnly(listSpec)
}
